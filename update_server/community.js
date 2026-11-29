"use strict";

const crypto = require("crypto");
const fs = require("fs");
const path = require("path");

const CLIENT_ID_PATTERN = /^[a-f0-9-]{16,64}$/i;
const FEEDBACK_ID_PATTERN = /^[a-f0-9-]{36}$/i;
const TICKET_LIMIT = 20;
const DIAGNOSTIC_DETAILS_LIMIT = 1_200_000;

function normalizeClientId(value) {
  const id = String(value || "").trim();
  return CLIENT_ID_PATTERN.test(id) ? id.toLowerCase() : "";
}

function normalizeFeedback(value) {
  const source = value && typeof value === "object" ? value : {};
  return {
    message: String(source.message || "").trim().slice(0, 2000),
    contact: String(source.contact || "").trim().slice(0, 200),
    appVersion: String(source.appVersion || "").trim().slice(0, 80),
    ...normalizeVersionStatus(source),
  };
}

function normalizeDiagnostic(value) {
  const source = value && typeof value === "object" ? value : {};
  return {
    kind: source.kind === "crash" ? "crash" : "snapshot",
    summary: String(source.summary || "").trim().slice(0, 500),
    details: String(source.details || "").trim().slice(0, DIAGNOSTIC_DETAILS_LIMIT),
    appVersion: String(source.appVersion || "").trim().slice(0, 80),
    ...normalizeVersionStatus(source),
    feedbackId: FEEDBACK_ID_PATTERN.test(String(source.feedbackId || "").trim())
      ? String(source.feedbackId).trim().toLowerCase() : "",
  };
}

// These are the client's last checked channel/version, not a server verification of the APK.
function normalizeVersionStatus(source) {
  if (!("latestKnownVersion" in source) && !("actualPackage" in source)) return {};
  const latestCode = Number(source.latestKnownVersionCode);
  const known = source.versionStatusKnown === true && Number.isSafeInteger(latestCode) && latestCode > 0;
  const bounded = (value, max) => Number.isInteger(value) && value >= -1 && value <= max ? value : -1;
  const actualPackage = String(source.actualPackage || "").trim().slice(0, 200);
  return {
    updateChannel: source.updateChannel === "beta" ? "beta" : "stable",
    latestKnownVersion: String(source.latestKnownVersion || "").trim().slice(0, 80),
    latestKnownVersionCode: known ? latestCode : 0,
    versionStatusKnown: known,
    outdated: known && typeof source.outdated === "boolean" ? source.outdated : null,
    daysBehind: bounded(source.daysBehind, 36500),
    releasesBehind: bounded(source.releasesBehind, 10000),
    versionCheckedAt: Number.isSafeInteger(source.versionCheckedAt) && source.versionCheckedAt > 0
      ? source.versionCheckedAt : 0,
    expectedPackage: "com.zuoqirun.lyricscompanion",
    actualPackage,
    packageMatches: actualPackage ? actualPackage === "com.zuoqirun.lyricscompanion" : null,
  };
}

function appendJsonLine(filePath, entry) {
  fs.mkdirSync(path.dirname(filePath), {recursive: true});
  fs.appendFileSync(filePath, JSON.stringify(entry) + "\n", {encoding: "utf8", mode: 0o600});
}

function readJsonLines(filePath) {
  if (!fs.existsSync(filePath)) return [];
  return fs.readFileSync(filePath, "utf8").split(/\r?\n/).filter(Boolean).flatMap((line) => {
    try { return [JSON.parse(line)]; } catch (_error) { return []; }
  });
}

function tokenHash(value) {
  return crypto.createHash("sha256").update(String(value || "")).digest("hex");
}

function sameToken(expectedHash, token) {
  const expected = Buffer.from(String(expectedHash || ""), "hex");
  const actual = Buffer.from(tokenHash(token), "hex");
  return expected.length === actual.length && crypto.timingSafeEqual(expected, actual);
}

class OnlineTracker {
  constructor(ttlMs = 120_000, maximumClients = 10_000) {
    this.ttlMs = Math.max(30_000, Number(ttlMs) || 120_000);
    this.maximumClients = Math.max(100, Number(maximumClients) || 10_000);
    this.clients = new Map();
  }

  heartbeat(clientId, now = Date.now()) {
    const id = normalizeClientId(clientId);
    if (!id) throw new Error("invalid client id");
    this.prune(now);
    if (!this.clients.has(id)) {
      while (this.clients.size >= this.maximumClients) this.clients.delete(this.clients.keys().next().value);
    } else this.clients.delete(id);
    this.clients.set(id, now);
    return this.clients.size;
  }

  count(now = Date.now()) { this.prune(now); return this.clients.size; }

  prune(now = Date.now()) {
    const oldest = now - this.ttlMs;
    for (const [id, seenAt] of this.clients) if (seenAt < oldest) this.clients.delete(id);
  }
}

class RateLimitedStore {
  constructor(filePath, minimumIntervalMs = 60_000) {
    this.filePath = filePath;
    this.minimumIntervalMs = Math.max(1_000, Number(minimumIntervalMs) || 60_000);
    this.lastSubmission = new Map();
  }

  checkRate(clientId, now, rateKey) {
    const id = normalizeClientId(clientId);
    if (!id) throw new Error("invalid client id");
    const keys = [`client:${id}`];
    if (rateKey) keys.push(`source:${String(rateKey)}`);
    const previous = Math.max(...keys.map((key) => this.lastSubmission.get(key) || 0));
    if (now - previous < this.minimumIntervalMs) {
      const error = new Error("submission rate limited");
      error.code = "RATE_LIMITED";
      throw error;
    }
    for (const key of keys) this.lastSubmission.set(key, now);
    const oldest = now - this.minimumIntervalMs * 3;
    for (const [key, submittedAt] of this.lastSubmission) if (submittedAt < oldest) this.lastSubmission.delete(key);
    return id;
  }
}

class FeedbackStore extends RateLimitedStore {
  constructor(filePath, minimumIntervalMs = 60_000, repliesPath = "") {
    super(filePath, minimumIntervalMs);
    this.repliesPath = repliesPath || filePath.replace(/\.jsonl$/i, "-replies.jsonl");
  }

  submit(clientId, value, now = Date.now(), rateKey = "") {
    this.checkRate(clientId, now, rateKey);
    const feedback = normalizeFeedback(value);
    if (feedback.message.length < 5) throw new Error("feedback is too short");
    const replyToken = crypto.randomBytes(24).toString("base64url");
    const entry = {
      id: crypto.randomUUID(), createdAt: new Date(now).toISOString(), ...feedback,
      replyTokenHash: tokenHash(replyToken),
    };
    appendJsonLine(this.filePath, entry);
    return {...this.publicFeedback(entry), replyToken};
  }

  list(limit = 20) {
    const replies = this.repliesByFeedback();
    return readJsonLines(this.filePath).slice(-Math.max(1, Math.min(500, Number(limit) || 100))).reverse()
      .map((entry) => ({...this.publicFeedback(entry), replies: replies.get(entry.id) || []}));
  }

  addReply(feedbackId, message, now = Date.now()) {
    const target = readJsonLines(this.filePath).find((entry) => entry.id === feedbackId);
    if (!target) { const error = new Error("feedback not found"); error.code = "NOT_FOUND"; throw error; }
    const text = String(message || "").trim().slice(0, 4000);
    if (text.length < 1) throw new Error("reply is too short");
    const reply = {id: crypto.randomUUID(), feedbackId, createdAt: new Date(now).toISOString(), message: text};
    appendJsonLine(this.repliesPath, reply);
    return reply;
  }

  repliesForTickets(tickets) {
    const requested = Array.isArray(tickets) ? tickets.slice(0, TICKET_LIMIT) : [];
    const entries = new Map(readJsonLines(this.filePath).map((entry) => [entry.id, entry]));
    const allowed = new Set();
    for (const ticket of requested) {
      const entry = entries.get(String(ticket && ticket.id || ""));
      if (entry && sameToken(entry.replyTokenHash, ticket.token)) allowed.add(entry.id);
    }
    return readJsonLines(this.repliesPath).filter((reply) => allowed.has(reply.feedbackId));
  }

  repliesByFeedback() {
    const result = new Map();
    for (const reply of readJsonLines(this.repliesPath)) {
      if (!result.has(reply.feedbackId)) result.set(reply.feedbackId, []);
      result.get(reply.feedbackId).push(reply);
    }
    return result;
  }

  publicFeedback(entry) {
    return {id: entry.id, createdAt: entry.createdAt, message: entry.message,
      contact: entry.contact, appVersion: entry.appVersion, ...normalizeVersionStatus(entry)};
  }
}

class DiagnosticStore extends RateLimitedStore {
  submit(clientId, value, now = Date.now(), rateKey = "") {
    this.checkRate(clientId, now, rateKey);
    const report = normalizeDiagnostic(value);
    if (!report.summary && !report.details) throw new Error("diagnostic is empty");
    const entry = {id: crypto.randomUUID(), createdAt: new Date(now).toISOString(), ...report};
    appendJsonLine(this.filePath, entry);
    return entry;
  }

  /**
   * 读取诊断记录（新 → 旧）。
   *
   * <p>默认返回全量（管理面板要渲染 `details`）；`summary: true` 时去掉正文、只留长度与开头
   * 300 字，给"在聊天窗口里读日志"这类客户端用——单条 details 上限 1.2 MB，30 条全量能到几十 MB。
   *
   * @param {number|string} limit 最多几条（1..50）。
   * @param {{summary?: boolean, kind?: string}} [options] `kind` 过滤 crash / snapshot。
   */
  list(limit = 100, options = {}) {
    const wanted = Math.max(1, Math.min(50, Number(limit) || 20));
    const detailsLimit = Math.max(0, Math.floor(Number(options.detailsLimit) || 0));
    const entries = this.cachedEntries().slice(-wanted).reverse();
    const filtered = options.kind
      ? entries.filter((entry) => entry.kind === options.kind) : entries;
    if (!options.summary && !detailsLimit) return filtered;
    return filtered.map(({details, ...rest}) => {
      const text = details || "";
      // summary：只留长度与前 300 字（聊天窗口用）；detailsLimit：截到指定长度并标记 truncated，
      // 管理面板列表用——30 条 × 1.2 MB 的正文是加载慢的主因（issue #199 诊断排查时实测）。
      const preview = options.summary ? 300 : Math.min(text.length, detailsLimit);
      return {...rest, detailsLength: text.length,
        detailsPreview: text.slice(0, preview),
        ...(options.summary ? {} : {details: text.slice(0, preview),
          detailsTruncated: text.length > preview})};
    });
  }

  /**
   * 解析一次 jsonl、按文件 mtime + size 缓存：诊断文件可以到几十 MB，
   * 每次 `/api/admin/diagnostics` 都整份重读会让面板加载从几十毫秒拖到几秒。
   */
  cachedEntries() {
    let stat;
    try {
      stat = fs.statSync(this.filePath);
    } catch (_error) {
      this.cache = null;
      return [];
    }
    if (this.cache && this.cache.mtimeMs === stat.mtimeMs && this.cache.size === stat.size) {
      return this.cache.entries;
    }
    const entries = readJsonLines(this.filePath);
    this.cache = {mtimeMs: stat.mtimeMs, size: stat.size, entries};
    return entries;
  }

  /** 按 id 取一条完整记录（含 details）；id 不合法或不存在时返回 null。 */
  get(id) {
    const wanted = String(id || "").trim().toLowerCase();
    if (!/^[a-f0-9-]{36}$/.test(wanted)) return null;
    return this.cachedEntries().find((entry) =>
      String(entry.id || "").toLowerCase() === wanted) || null;
  }
}

module.exports = {FeedbackStore, DiagnosticStore, OnlineTracker, normalizeClientId, normalizeFeedback,
  normalizeDiagnostic};
