package com.xnacro.hazri;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

/**
 * Application entry point holding the single {@link AppContainer} and applying saved language preference.
 */
public final class HazriApp extends Application {

    private AppContainer container;

    @Override
    public void onCreate() {
        super.onCreate();
        container = new AppContainer(this);
        String lang = container.tokenStore.getLanguage();
        if ("hi".equals(lang)) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("hi"));
        }
    }

    public AppContainer container() {
        return container;
    }
}
