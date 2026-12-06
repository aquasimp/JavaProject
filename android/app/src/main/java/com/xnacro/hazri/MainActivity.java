package com.xnacro.hazri;

import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.xnacro.hazri.databinding.ActivityMainBinding;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Main single-activity host for the Hazri Android client, coordinating Navigation Component,
 * bottom navigation tabs, global session-expiry redirect, and persistent DEMO mode visibility (§10.1).
 */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private NavController navController;
    private AppBarConfiguration appBarConfiguration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setSupportActionBar(binding.topAppBar);

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainRoot, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            binding.appBarLayout.setPadding(sys.left, sys.top, sys.right, 0);
            v.setPadding(sys.left, 0, sys.right, sys.bottom);
            return insets;
        });

        NavHostFragment navHost = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);
        if (navHost == null) {
            throw new IllegalStateException("NavHostFragment missing from activity_main.xml");
        }
        navController = navHost.getNavController();

        Set<Integer> topLevel = new HashSet<>(Arrays.asList(
                R.id.launcherFragment,
                R.id.welcomeAuthFragment,
                R.id.deviceSetupFragment,
                R.id.studentHomeFragment,
                R.id.studentAttendanceFragment,
                R.id.studentProfileFragment,
                R.id.teacherHomeFragment
        ));
        appBarConfiguration = new AppBarConfiguration.Builder(topLevel).build();
        NavigationUI.setupActionBarWithNavController(this, navController, appBarConfiguration);
        NavigationUI.setupWithNavController(binding.bottomNavStudent, navController);

        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            int id = destination.getId();
            boolean hideToolbar = id == R.id.launcherFragment
                    || id == R.id.welcomeAuthFragment;
            binding.topAppBar.setVisibility(hideToolbar ? View.GONE : View.VISIBLE);

            boolean showStudentTabs = id == R.id.studentHomeFragment
                    || id == R.id.studentAttendanceFragment
                    || id == R.id.studentProfileFragment;
            binding.bottomNavStudent.setVisibility(showStudentTabs ? View.VISIBLE : View.GONE);
            tintToolbarIconsWhite();
            refreshDemoBanner();
        });

        appContainer().setSessionExpiredCallback(() -> {
            refreshDemoBanner();
            if (!isFinishing() && navController.getCurrentDestination() != null
                    && navController.getCurrentDestination().getId() != R.id.welcomeAuthFragment) {
                navController.navigate(R.id.action_global_to_welcome);
            }
        });

        refreshDemoBanner();
    }

    @Override
    public boolean onSupportNavigateUp() {
        return (navController != null && NavigationUI.navigateUp(navController, appBarConfiguration))
                || super.onSupportNavigateUp();
    }

    public AppContainer appContainer() {
        return ((HazriApp) getApplication()).container();
    }

    public void refreshDemoBanner() {
        if (binding == null) {
            return;
        }
        boolean demo = appContainer().tokenStore.isDemoSecurityMode();
        binding.demoBanner.setVisibility(demo ? View.VISIBLE : View.GONE);
    }

    private void tintToolbarIconsWhite() {
        Drawable nav = binding.topAppBar.getNavigationIcon();
        if (nav != null) {
            Drawable wrapped = DrawableCompat.wrap(nav.mutate());
            DrawableCompat.setTint(wrapped, Color.WHITE);
            binding.topAppBar.setNavigationIcon(wrapped);
        }
        Drawable overflow = binding.topAppBar.getOverflowIcon();
        if (overflow != null) {
            Drawable wrapped = DrawableCompat.wrap(overflow.mutate());
            DrawableCompat.setTint(wrapped, Color.WHITE);
            binding.topAppBar.setOverflowIcon(wrapped);
        }
    }
}
