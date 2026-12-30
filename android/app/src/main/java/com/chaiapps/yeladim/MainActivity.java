package com.chaiapps.yeladim;

import android.os.Bundle;
import android.view.WindowManager;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        UpdaterPlugin.guard(this);
        registerPlugin(UpdaterPlugin.class);
        super.onCreate(savedInstanceState);
        // המסך לא נכבה באמצע משחק
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
}
