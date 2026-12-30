package com.roco.mobileweb.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

public final class LaunchActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent launch = new Intent();
        launch.setComponent(new ComponentName(
                "io.github.coderleexl.rocoapp",
                "io.github.coderleexl.rocoapp.MainActivity"
        ));
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivity(launch);
        } catch (ActivityNotFoundException | SecurityException error) {
            Toast.makeText(this, "请先安装“时光匣”作为网页运行内核", Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
