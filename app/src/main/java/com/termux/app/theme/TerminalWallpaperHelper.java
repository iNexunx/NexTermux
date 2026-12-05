package com.termux.app.theme;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;

import androidx.preference.PreferenceManager;

import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.terminal.TextStyle;
import com.termux.view.TerminalView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public final class TerminalWallpaperHelper {

    public static final String PREF_WALLPAPER_URI = "m3_terminal_wallpaper_uri";
    private static final String WALLPAPER_FILE = "terminal_wallpaper.jpg";

    private static Bitmap sCachedWallpaperBitmap;
    private static int sCachedWallpaperOverlayColor;
    private static String sCachedWallpaperPath;
    private static long sCachedWallpaperMtime;
    private static long sCachedWallpaperSize;
    private static int sCachedWallpaperSampleMax;

    private TerminalWallpaperHelper() {}

    public static Bitmap getCachedWallpaperBitmap() { return sCachedWallpaperBitmap; }

    public static int getCachedWallpaperOverlayColor() { return sCachedWallpaperOverlayColor; }

    private static boolean canReuseCachedBitmap(File file, int sampleMax) {
        return sCachedWallpaperBitmap != null && !sCachedWallpaperBitmap.isRecycled()
            && file != null
            && sCachedWallpaperSampleMax == sampleMax
            && file.getAbsolutePath().equals(sCachedWallpaperPath)
            && sCachedWallpaperMtime == file.lastModified()
            && sCachedWallpaperSize == file.length();
    }

    public static String getWallpaperUri(Context context) {
        if (context == null) return "";
        return PreferenceManager.getDefaultSharedPreferences(context).getString(PREF_WALLPAPER_URI, "");
    }

    public static boolean hasWallpaper(Context context) {
        String uri = getWallpaperUri(context);
        return uri != null && !uri.isEmpty() && getWallpaperFile(context).exists();
    }

    public static File getWallpaperFile(Context context) {
        return new File(context.getFilesDir(), WALLPAPER_FILE);
    }

    public static boolean importWallpaper(Context context, Uri sourceUri) {
        if (context == null || sourceUri == null) return false;
        File target = getWallpaperFile(context);
        File temp = new File(context.getFilesDir(), WALLPAPER_FILE + ".tmp");
        try (InputStream in = context.getContentResolver().openInputStream(sourceUri);
             FileOutputStream out = new FileOutputStream(temp)) {
            if (in == null) return false;
            byte[] buf = new byte[8192];
            int read;
            while ((read = in.read(buf)) != -1) out.write(buf, 0, read);
            out.flush();
            if (target.exists() && !target.delete()) {
                // best effort; rename may still succeed on some filesystems
            }
            if (!temp.renameTo(target)) {
                try (InputStream in2 = new java.io.FileInputStream(temp);
                     FileOutputStream out2 = new FileOutputStream(target)) {
                    while ((read = in2.read(buf)) != -1) out2.write(buf, 0, read);
                }
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(PREF_WALLPAPER_URI, Uri.fromFile(target).toString())
                .apply();
            return true;
        } catch (Throwable ignored) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return false;
        }
    }

    public static void clearWallpaper(Context context) {
        if (context == null) return;
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove(PREF_WALLPAPER_URI).apply();
        File file = getWallpaperFile(context);
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
        clearCachedBitmap();
    }

    private static void clearCachedBitmap() {
        sCachedWallpaperBitmap = null;
        sCachedWallpaperOverlayColor = 0;
        sCachedWallpaperPath = null;
        sCachedWallpaperMtime = 0L;
        sCachedWallpaperSize = 0L;
        sCachedWallpaperSampleMax = 0;
    }

    public static void applyToActivity(Activity activity) {
        if (!(activity instanceof TermuxActivity)) return;
        TermuxActivity ta = (TermuxActivity) activity;
        TerminalView terminalView = ta.findViewById(R.id.terminal_view);
        View contentContainer = ta.findViewById(R.id.terminal_content_container);
        ImageView wallpaperView = ta.findViewById(R.id.terminal_wallpaper_image);
        View wallpaperOverlay = ta.findViewById(R.id.terminal_wallpaper_overlay);
        View wallpaperContainer = ta.findViewById(R.id.terminal_wallpaper_container);
        View toolbarContainer = ta.findViewById(R.id.terminal_toolbar_container);
        View stripContainer = ta.findViewById(R.id.session_strip_container);
        View rootRelative = ta.findViewById(R.id.activity_termux_root_relative_layout);
        View rootView = ta.findViewById(R.id.activity_termux_root_view);
        boolean hasViews = terminalView != null && contentContainer != null && wallpaperView != null;

        if (!hasWallpaper(ta)) {
            boolean wasApplied = sCachedWallpaperBitmap != null || (wallpaperView != null && wallpaperView.getVisibility() == View.VISIBLE);
            sCachedWallpaperBitmap = null;
            sCachedWallpaperOverlayColor = 0;
            sCachedWallpaperPath = null;
            sCachedWallpaperMtime = 0L;
            sCachedWallpaperSize = 0L;
            sCachedWallpaperSampleMax = 0;
            if (wasApplied && hasViews) {
                wallpaperView.setImageDrawable(null);
                wallpaperView.setVisibility(View.GONE);
                if (wallpaperOverlay != null) {
                    wallpaperOverlay.setBackground(null);
                    wallpaperOverlay.setVisibility(View.GONE);
                }
                contentContainer.setBackground(null);
                if (wallpaperContainer != null) wallpaperContainer.setBackground(null);
                if (rootRelative != null) rootRelative.setBackground(null);
                if (rootView != null) rootView.setBackground(null);
                restoreToolbarBackground(ta, toolbarContainer);
                restoreContainerBackground(ta, stripContainer);
                terminalView.setBackground(null);
                terminalView.setTerminalWallpaper(null, 0);
                terminalView.setTerminalBackgroundAlpha(1f);
                terminalView.invalidate();
                ta.refreshSessionStrip();
            }
            return;
        }

        File wallpaperFile = getWallpaperFile(ta);
        int sampleMax = computeWallpaperSampleMax(ta, wallpaperContainer != null ? wallpaperContainer : contentContainer);
        Bitmap bitmap = decodeWallpaper(wallpaperFile, sampleMax);
        if (bitmap == null) {
            clearWallpaper(ta);
            applyToActivity(activity);
            return;
        }

        int terminalBg = getTerminalBackgroundColor(terminalView);
        int overlayColor = withAlpha(terminalBg, 0x66);
        sCachedWallpaperBitmap = bitmap;
        sCachedWallpaperOverlayColor = overlayColor;

        if (hasViews) {
            wallpaperView.setImageBitmap(bitmap);
            wallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            wallpaperView.setVisibility(View.VISIBLE);
            if (wallpaperOverlay != null) {
                wallpaperOverlay.setBackgroundColor(overlayColor);
                wallpaperOverlay.setVisibility(View.VISIBLE);
            }
            contentContainer.setBackground(null);
            if (wallpaperContainer != null) wallpaperContainer.setBackground(null);
            if (rootRelative != null) rootRelative.setBackground(null);
            if (rootView != null) rootView.setBackground(null);
            applyToolbarBackground(ta, toolbarContainer);
            if (stripContainer != null) stripContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            terminalView.setBackground(null);
            terminalView.setTerminalWallpaper(bitmap, overlayColor);
            terminalView.setTerminalBackgroundAlpha(0f);
            terminalView.invalidate();
        }
        ta.refreshSessionStrip();
    }

    private static int computeWallpaperSampleMax(Activity activity, View target) {
        int w = target != null ? target.getWidth() : 0;
        int h = target != null ? target.getHeight() : 0;
        if (w <= 0 || h <= 0) {
            try {
                android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
                w = dm.widthPixels;
                h = dm.heightPixels;
            } catch (Throwable ignored) {
                w = 1080;
                h = 1920;
            }
        }
        int max = Math.max(w, h);
        // Cap to keep memory/decoding cheap while still looking sharp on-screen.
        max = Math.max(720, Math.min(max, 1920));
        return max;
    }

    private static Bitmap decodeWallpaper(File file, int sampleMax) {
        try {
            if (canReuseCachedBitmap(file, sampleMax)) return sCachedWallpaperBitmap;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            int max = Math.max(720, sampleMax);
            int sample = 1;
            while ((bounds.outWidth / sample) > max || (bounds.outHeight / sample) > max) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = Math.max(1, sample);
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap decoded = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
            if (decoded != null) {
                sCachedWallpaperPath = file.getAbsolutePath();
                sCachedWallpaperMtime = file.lastModified();
                sCachedWallpaperSize = file.length();
                sCachedWallpaperSampleMax = sampleMax;
            }
            return decoded;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int getTerminalBackgroundColor(TerminalView terminalView) {
        try {
            if (terminalView.getCurrentSession() != null && terminalView.getCurrentSession().getEmulator() != null) {
                return terminalView.getCurrentSession().getEmulator().mColors.mCurrentColors[TextStyle.COLOR_INDEX_BACKGROUND];
            }
        } catch (Throwable ignored) {}
        try {
            return com.termux.shared.theme.ThemeUtils.getSystemAttrColor(terminalView.getContext(), android.R.attr.windowBackground, 0xFF000000);
        } catch (Throwable ignored) {}
        return 0xFF000000;
    }

    private static void applyToolbarBackground(Activity activity, View toolbarContainer) {
        if (toolbarContainer instanceof com.google.android.material.card.MaterialCardView) {
            ((com.google.android.material.card.MaterialCardView) toolbarContainer)
                .setCardBackgroundColor(android.graphics.Color.TRANSPARENT);
        } else if (toolbarContainer != null) {
            toolbarContainer.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        }
        View textInput = activity.findViewById(R.id.terminal_toolbar_text_input);
        if (textInput != null) textInput.setBackgroundColor(android.graphics.Color.TRANSPARENT);
    }

    private static void restoreToolbarBackground(Activity activity, View toolbarContainer) {
        int surface = resolveColorSurface(activity);
        if (toolbarContainer instanceof com.google.android.material.card.MaterialCardView) {
            ((com.google.android.material.card.MaterialCardView) toolbarContainer)
                .setCardBackgroundColor(surface);
        } else if (toolbarContainer != null) {
            toolbarContainer.setBackgroundColor(surface);
        }
        View textInput = activity.findViewById(R.id.terminal_toolbar_text_input);
        if (textInput != null) textInput.setBackgroundResource(R.drawable.m3_session_pill);
    }

    private static int resolveColorSurface(Activity activity) {
        try {
            android.util.TypedValue outValue = new android.util.TypedValue();
            if (activity.getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurface, outValue, true)) {
                return outValue.data;
            }
        } catch (Throwable ignored) {}
        return android.graphics.Color.TRANSPARENT;
    }

    private static void restoreContainerBackground(Activity activity, View view) {
        if (view == null) return;
        try {
            android.util.TypedValue outValue = new android.util.TypedValue();
            if (activity.getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurface, outValue, true)) {
                view.setBackgroundColor(outValue.data);
                return;
            }
        } catch (Throwable ignored) {}
        view.setBackground(null);
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
