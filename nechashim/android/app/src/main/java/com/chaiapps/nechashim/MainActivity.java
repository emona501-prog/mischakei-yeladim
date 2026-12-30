package com.chaiapps.nechashim;

import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.WebView;

import androidx.activity.OnBackPressedCallback;

import com.getcapacitor.BridgeActivity;
import com.getcapacitor.WebViewListener;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle b) {
        bridgeBuilder.addWebViewListener(new WebViewListener() {
            @Override
            public void onPageLoaded(WebView w) {
                // באפליקציה של הנחשים אין לאן לחזור, אז הקישור לטריוויה מוסתר
                w.evaluateJavascript("document.querySelectorAll('a.back[href=\"./\"]').forEach(function(a){a.style.display='none'})", null);
            }
        });
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // כפתור החזרה: צעד אחד אחורה בתוך המשחק, ורק ממסך הבית יוצאים
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                WebView w = getBridge() == null ? null : getBridge().getWebView();
                if (w != null && w.canGoBack()) w.goBack(); else finish();
            }
        });
    }
}
