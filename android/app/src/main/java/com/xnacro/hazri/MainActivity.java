package com.xnacro.hazri;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.xnacro.hazri.databinding.ActivityMainBinding;

/**
 * Main single-activity host for the Hazri Android client.
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityMainBinding binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
    }
}
