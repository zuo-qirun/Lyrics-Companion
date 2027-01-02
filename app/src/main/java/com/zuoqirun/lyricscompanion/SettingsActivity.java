package com.zuoqirun.lyricscompanion;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

/** Keep settings controls and dialogs on the same dark surface, independent of lyric colors. */
abstract class SettingsActivity extends AppCompatActivity {
    @Override protected void onCreate(Bundle state) {
        getDelegate().setLocalNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        super.onCreate(state);
    }
}
