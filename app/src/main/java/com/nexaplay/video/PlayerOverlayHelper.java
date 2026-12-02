package com.nexaplay.video;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import org.videolan.libvlc.MediaPlayer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class PlayerOverlayHelper {

    interface Host extends PlayerDialogsHelper.Host {
        void onOverlayDrawerOpened();
        void onOverlayDrawerClosed();
        void onSpeedClicked();
        void onBgPlayClicked();
        void onMuteClicked();
        void onRotateClicked();
        void onScreenshotClicked();
        void onNightModeClicked();
        void onMirrorClicked();
        void onQueueClicked();
        void onShareClicked();
        void onAddToPlaylistClicked();
        void onToggleFavouriteClicked();
        void onRefreshQuickTools();

        boolean isBgPlayActive();
        boolean isMutedActive();
        boolean isNightModeActive();
        boolean isMirroredActive();
        boolean isVideoDisplayEnabled();
        void setVideoDisplayEnabled(boolean enabled);
        boolean areShortcutsEnabled();
        void setShortcutsEnabled(boolean enabled);

        float getCurrentSpeed();
        int getVolumeBoost();
        void setVolumeBoost(int boost);
        void onToggleSwAudioDecoder(boolean enabled);
        void onToggleStereoMono();
        void openExternalAudioPicker();

        int getActiveDecoderMode();
        void onDecoderSelected(int mode, boolean fileOnly);

        @Nullable String getExternalSubtitleName();
        boolean isUsingExternalSubtitle();
        void selectExternalSubtitle();
        void selectEmbeddedSubtitleTrack(int trackId, String trackName);
        int getSubSpeedPercent();
        void setSubSpeedPercent(int pct);
        void resetSubtitlePosition();
    }

    static final class QuickToolDef {
        final String key;
        final String label;
        final int iconRes;
        boolean enabled;

        QuickToolDef(String key, String label, int iconRes, boolean enabled) {
            this.key = key;
            this.label = label;
            this.iconRes = iconRes;
            this.enabled = enabled;
        }
    }

    private static final List<QuickToolDef> DEFAULT_TOOLS = Arrays.asList(
            new QuickToolDef("rotate", "Rotate Screen", R.drawable.ic_rotate, true),
            new QuickToolDef("bgplay", "Background Play", R.drawable.ic_headphone, true),
            new QuickToolDef("mute", "Mute Audio", R.drawable.ic_volume, true),
            new QuickToolDef("speed", "Speed", R.drawable.ic_speed, true),
            new QuickToolDef("eq", "Equalizer", R.drawable.ic_eq_bars, true),
            new QuickToolDef("screenshot", "Screenshot", R.drawable.ic_screenshot, true),
            new QuickToolDef("night", "Night Mode", R.drawable.ic_moon, true),
            new QuickToolDef("sleep", "Sleep Timer", R.drawable.ic_sleep, true),
            new QuickToolDef("mirror", "Mirror Flip", R.drawable.ic_flip, true),
            new QuickToolDef("queue", "Playing Queue", R.drawable.ic_playlist_play, true),
            new QuickToolDef("customize", "Customize", R.drawable.ic_customize, true)
    );

    private PlayerOverlayHelper() {}

    static List<QuickToolDef> loadQuickTools(PrefsManager prefs) {
        ArrayList<QuickToolDef> out = new ArrayList<>();
        String raw = prefs != null ? prefs.getQuickToolsConfig() : "";
        if (raw != null && !raw.trim().isEmpty()) {
            String[] entries = raw.split(",");
            for (String e : entries) {
                String[] kv = e.split(":");
                String k = kv[0].trim();
                boolean en = kv.length < 2 || !"0".equals(kv[1].trim());
                QuickToolDef def = findDefaultTool(k);
                if (def != null && !containsKey(out, k)) {
                    out.add(new QuickToolDef(def.key, def.label, def.iconRes, en));
                }
            }
        }
        for (QuickToolDef def : DEFAULT_TOOLS) {
            if (!containsKey(out, def.key)) {
                out.add(new QuickToolDef(def.key, def.label, def.iconRes, def.enabled));
            }
        }
        return out;
    }

    private static QuickToolDef findDefaultTool(String key) {
        for (QuickToolDef d : DEFAULT_TOOLS) if (d.key.equals(key)) return d;
        return null;
    }

    private static boolean containsKey(List<QuickToolDef> list, String key) {
        for (QuickToolDef d : list) if (d.key.equals(key)) return true;
        return false;
    }

    static void saveQuickTools(PrefsManager prefs, List<QuickToolDef> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(',');
            QuickToolDef d = list.get(i);
            sb.append(d.key).append(':').append(d.enabled ? '1' : '0');
        }
        prefs.setQuickToolsConfig(sb.toString());
    }

    static void populateQuickToolsBar(
            PlayerActivity act,
            Host host,
            LinearLayout primaryRow,
            LinearLayout extraRow,
            boolean isLandscape) {
        if (primaryRow == null || extraRow == null) return;
        primaryRow.removeAllViews();
        extraRow.removeAllViews();

        List<QuickToolDef> all = loadQuickTools(host.getPrefs());
        ArrayList<QuickToolDef> visible = new ArrayList<>();
        for (QuickToolDef t : all) {
            if (t.enabled || "customize".equals(t.key)) {
                visible.add(t);
            }
        }

        int primaryCap = 4;
        int btnSz = UiHelper.dp(act, isLandscape ? 40 : 36);
        int gap = UiHelper.dp(act, isLandscape ? 10 : 8);
        for (int i = 0; i < visible.size(); i++) {
            QuickToolDef tool = visible.get(i);
            View btn = createQuickToolCircle(act, host, tool);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(btnSz, btnSz);
            lp.setMarginEnd(gap);
            if (i < primaryCap) {
                primaryRow.addView(btn, lp);
            } else {
                extraRow.addView(btn, lp);
            }
        }
    }

    private static View createQuickToolCircle(PlayerActivity act, Host host, QuickToolDef tool) {
        int accent = host.getPrefs().getAccentColor();
        if ("speed".equals(tool.key)) {
            TextView tv = new TextView(act);
            tv.setBackgroundResource(R.drawable.bg_player_tool_circle);
            tv.setGravity(Gravity.CENTER);
            float spd = host.getCurrentSpeed();
            String label = Math.abs(spd - Math.round(spd)) < 0.03f
                    ? Math.round(spd) + "X"
                    : String.format(Locale.US, "%.2gx", spd).toUpperCase(Locale.US);
            tv.setText(label);
            tv.setTextColor(Math.abs(spd - 1.0f) > 0.03f ? accent : Color.WHITE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setContentDescription(tool.label);
            tv.setOnClickListener(v -> dispatchToolClick(act, host, tool.key));
            return tv;
        }

        ImageView iv = new ImageView(act);
        iv.setBackgroundResource(R.drawable.bg_player_tool_circle);
        int pad = UiHelper.dp(act, 9);
        iv.setPadding(pad, pad, pad, pad);
        iv.setContentDescription(tool.label);

        boolean active = false;
        int icon = tool.iconRes;
        switch (tool.key) {
            case "bgplay": active = host.isBgPlayActive(); break;
            case "mute":
                active = host.isMutedActive();
                icon = active ? R.drawable.ic_mute : R.drawable.ic_volume;
                break;
            case "night": active = host.isNightModeActive(); break;
            case "mirror": active = host.isMirroredActive(); break;
            case "sleep": active = host.isSleepAtEnd() || host.isSleepAtQueueEnd(); break;
            default: break;
        }
        iv.setImageResource(icon);
        iv.setImageTintList(ColorStateList.valueOf(active ? accent : Color.WHITE));
        iv.setOnClickListener(v -> dispatchToolClick(act, host, tool.key));
        return iv;
    }

    private static void dispatchToolClick(PlayerActivity act, Host host, String key) {
        switch (key) {
            case "eq":
                if (isLandscape(act)) showEqualizerDrawer(act, host);
                else PlayerDialogsHelper.showEqualizerSheet(act, host);
                break;
            case "speed": host.onSpeedClicked(); break;
            case "bgplay": host.onBgPlayClicked(); break;
            case "mute": host.onMuteClicked(); break;
            case "rotate": host.onRotateClicked(); break;
            case "screenshot": host.onScreenshotClicked(); break;
            case "night": host.onNightModeClicked(); break;
            case "sleep": PlayerDialogsHelper.showSleepTimerSheet(act, host); break;
            case "mirror": host.onMirrorClicked(); break;
            case "queue": host.onQueueClicked(); break;
            case "customize": showCustomizeQuickToolsSheet(act, host); break;
        }
    }

    static boolean isLandscape(PlayerActivity act) {
        return act.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    static void showCustomizeQuickToolsSheet(PlayerActivity act, Host host) {
        final int token = host.beginModal();
        PrefsManager prefs = host.getPrefs();
        int accent = prefs.getAccentColor();
        List<QuickToolDef> items = loadQuickTools(prefs);

        BottomSheetDialog bs = new BottomSheetDialog(act);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_sheet_dark);
        root.setPadding(UiHelper.dp(act, 16), UiHelper.dp(act, 12), UiHelper.dp(act, 16), UiHelper.dp(act, 14));

        TextView title = new TextView(act);
        title.setText("Customize Quick Tools");
        title.setTextColor(0xFFF1F3F4);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, 0, 0, UiHelper.dp(act, 8));
        root.addView(title);

        MaxHeightScrollView scroll = new MaxHeightScrollView(act);
        scroll.setMaxHeightFraction(0.50f);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            list.removeAllViews();
            for (int i = 0; i < items.size(); i++) {
                final int idx = i;
                QuickToolDef def = items.get(i);
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(UiHelper.dp(act, 42));

                CheckBox cb = new CheckBox(act);
                cb.setChecked(def.enabled);
                cb.setEnabled(!"customize".equals(def.key));
                cb.setButtonTintList(ColorStateList.valueOf(accent));
                cb.setOnCheckedChangeListener((b, chk) -> {
                    def.enabled = chk;
                    saveQuickTools(prefs, items);
                    host.onRefreshQuickTools();
                });
                row.addView(cb);

                TextView tv = new TextView(act);
                tv.setText(def.label);
                tv.setTextColor(0xFFF1F3F4);
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));

                TextView up = makeOrderBtn(act, "▲", idx > 0);
                up.setOnClickListener(v -> {
                    if (idx > 0) {
                        QuickToolDef moved = items.remove(idx);
                        items.add(idx - 1, moved);
                        saveQuickTools(prefs, items);
                        host.onRefreshQuickTools();
                        rebuild[0].run();
                    }
                });
                row.addView(up);

                TextView dn = makeOrderBtn(act, "▼", idx < items.size() - 1);
                dn.setOnClickListener(v -> {
                    if (idx < items.size() - 1) {
                        QuickToolDef moved = items.remove(idx);
                        items.add(idx + 1, moved);
                        saveQuickTools(prefs, items);
                        host.onRefreshQuickTools();
                        rebuild[0].run();
                    }
                });
                row.addView(dn);
                list.addView(row);
            }
        };
        rebuild[0].run();

        scroll.addView(list);
        root.addView(scroll);

        TextView reset = new TextView(act);
        reset.setText("Reset Default Order");
        reset.setTextColor(accent);
        reset.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        reset.setTypeface(Typeface.DEFAULT_BOLD);
        reset.setGravity(Gravity.CENTER);
        reset.setMinimumHeight(UiHelper.dp(act, 40));
        reset.setOnClickListener(v -> {
            prefs.setQuickToolsConfig("");
            items.clear();
            items.addAll(loadQuickTools(prefs));
            host.onRefreshQuickTools();
            rebuild[0].run();
        });
        root.addView(reset);

        bs.setContentView(root);
        UiHelper.setupCompactPlayerSheet(bs);
        bs.setOnDismissListener(d -> host.endModal(token));
        bs.show();
    }

    private static TextView makeOrderBtn(PlayerActivity act, String txt, boolean enabled) {
        TextView tv = new TextView(act);
        tv.setText(txt);
        tv.setTextColor(enabled ? 0xFFB0B7C3 : 0xFF424752);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setGravity(Gravity.CENTER);
        tv.setMinimumWidth(UiHelper.dp(act, 34));
        tv.setMinimumHeight(UiHelper.dp(act, 36));
        return tv;
    }

    // --- LANDSCAPE GRADIENT RIGHT DRAWERS ---

    static void showAudioDrawer(PlayerActivity act, Host host) {
        FrameLayout backdrop = act.findViewById(R.id.rightDrawerBackdrop);
        LinearLayout content = act.findViewById(R.id.rightDrawerContent);
        MediaPlayer mp = host.getMediaPlayer();
        if (backdrop == null || content == null || mp == null) return;

        host.onOverlayDrawerOpened();
        content.removeAllViews();
        content.addView(makeDrawerTitle(act, "Audio Track"));

        MediaPlayer.TrackDescription[] tracks = mp.getAudioTracks();
        int curId = mp.getAudioTrack();
        if (tracks != null) {
            for (MediaPlayer.TrackDescription td : tracks) {
                if (td.id < 0) continue;
                String nm = (td.name == null || td.name.trim().isEmpty()) ? ("Audio Track " + td.id) : td.name.trim();
                content.addView(makeRadioRow(act, nm, td.id == curId, v -> {
                    mp.setAudioTrack(td.id);
                    dismissRightDrawer(act, host);
                    host.showHud("Audio: " + nm);
                }));
            }
        }
        content.addView(makeRadioRow(act, "Disable", curId < 0, v -> {
            mp.setAudioTrack(-1);
            dismissRightDrawer(act, host);
            host.showHud("Audio Disabled");
        }));

        // Checkbox: Use SW audio decoder
        PrefsManager prefs = host.getPrefs();
        LinearLayout swRow = new LinearLayout(act);
        swRow.setOrientation(LinearLayout.HORIZONTAL);
        swRow.setGravity(Gravity.CENTER_VERTICAL);
        swRow.setMinimumHeight(UiHelper.dp(act, 40));
        CheckBox cbSw = new CheckBox(act);
        cbSw.setChecked(prefs.isSwAudioDecoder());
        cbSw.setButtonTintList(ColorStateList.valueOf(0xFF4DA3FF));
        cbSw.setText("Use SW audio decoder");
        cbSw.setTextColor(Color.WHITE);
        cbSw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        cbSw.setOnCheckedChangeListener((b, chk) -> {
            dismissRightDrawer(act, host);
            host.onToggleSwAudioDecoder(chk);
        });
        swRow.addView(cbSw);
        content.addView(swRow);

        content.addView(makeDrawerDivider(act));

        content.addView(makeDrawerActionItem(act, "Open", true, v -> {
            dismissRightDrawer(act, host);
            host.openExternalAudioPicker();
        }));
        content.addView(makeDrawerActionItem(act,
                "Stereo mode (" + (prefs.isStereoMono() ? "Mono" : "Stereo") + ")", true, v -> {
                    dismissRightDrawer(act, host);
                    host.onToggleStereoMono();
                }));

        // Synchronization inline stepper
        TextView syncVal = makeStepperValueView(act, formatSyncSec(host.getAudioDelayMs()));
        content.addView(makeInlineStepperRow(act, "Synchronization", syncVal,
                v -> {
                    host.setAudioDelayMs(host.getAudioDelayMs() - 100L);
                    syncVal.setText(formatSyncSec(host.getAudioDelayMs()));
                },
                v -> {
                    host.setAudioDelayMs(host.getAudioDelayMs() + 100L);
                    syncVal.setText(formatSyncSec(host.getAudioDelayMs()));
                },
                v -> {
                    host.setAudioDelayMs(0L);
                    syncVal.setText("0.0s");
                    host.showHud("Audio Sync Reset");
                }));

        content.addView(makeDrawerActionItem(act, "Equalizer & Volume Boost", false, v -> showEqualizerDrawer(act, host)));

        backdrop.setVisibility(View.VISIBLE);
    }

    static void showSubtitleDrawer(PlayerActivity act, Host host) {
        FrameLayout backdrop = act.findViewById(R.id.rightDrawerBackdrop);
        LinearLayout content = act.findViewById(R.id.rightDrawerContent);
        MediaPlayer mp = host.getMediaPlayer();
        if (backdrop == null || content == null || mp == null) return;

        host.onOverlayDrawerOpened();
        content.removeAllViews();
        content.addView(makeDrawerTitle(act, "Subtitle"));

        String extName = host.getExternalSubtitleName();
        boolean usingExt = host.isUsingExternalSubtitle();
        int curSpu = mp.getSpuTrack();

        if (extName != null && !extName.isEmpty()) {
            content.addView(makeRadioRow(act, extName, usingExt, v -> {
                host.selectExternalSubtitle();
                dismissRightDrawer(act, host);
                host.showHud("Subtitle: " + extName);
            }));
        }

        MediaPlayer.TrackDescription[] tracks = mp.getSpuTracks();
        if (tracks != null) {
            for (MediaPlayer.TrackDescription td : tracks) {
                if (td.id < 0) continue;
                String nm = (td.name == null || td.name.trim().isEmpty()) ? ("Subtitle Track " + td.id) : td.name.trim();
                boolean selected = !usingExt && td.id == curSpu;
                content.addView(makeRadioRow(act, nm, selected, v -> {
                    host.selectEmbeddedSubtitleTrack(td.id, nm);
                    dismissRightDrawer(act, host);
                    host.showHud("Subtitle: " + nm);
                }));
            }
        }

        boolean disabled = !usingExt && curSpu < 0;
        content.addView(makeRadioRow(act, "Disable", disabled, v -> {
            host.selectEmbeddedSubtitleTrack(-1, "Disable");
            dismissRightDrawer(act, host);
            host.showHud("Subtitles Disabled");
        }));

        content.addView(makeDrawerDivider(act));

        content.addView(makeDrawerActionItem(act, "Open", true, v -> {
            dismissRightDrawer(act, host);
            host.openExternalSubtitlePicker();
        }));

        TextView syncVal = makeStepperValueView(act, formatSyncSec(host.getSubDelayMs()));
        content.addView(makeInlineStepperRow(act, "Synchronization", syncVal,
                v -> {
                    host.setSubDelayMs(host.getSubDelayMs() - 100L);
                    syncVal.setText(formatSyncSec(host.getSubDelayMs()));
                },
                v -> {
                    host.setSubDelayMs(host.getSubDelayMs() + 100L);
                    syncVal.setText(formatSyncSec(host.getSubDelayMs()));
                },
                v -> {
                    host.setSubDelayMs(0L);
                    syncVal.setText("0.0s");
                    host.showHud("Subtitle Sync Reset");
                }));

        TextView speedVal = makeStepperValueView(act, host.getSubSpeedPercent() + "%");
        content.addView(makeInlineStepperRow(act, "Speed", speedVal,
                v -> {
                    host.setSubSpeedPercent(host.getSubSpeedPercent() - 1);
                    speedVal.setText(host.getSubSpeedPercent() + "%");
                },
                v -> {
                    host.setSubSpeedPercent(host.getSubSpeedPercent() + 1);
                    speedVal.setText(host.getSubSpeedPercent() + "%");
                },
                v -> {
                    host.setSubSpeedPercent(100);
                    speedVal.setText("100%");
                    host.showHud("Subtitle Speed Reset");
                }));

        content.addView(makeDrawerActionItem(act, "Appearance", false, v -> {
            dismissRightDrawer(act, host);
            PlayerDialogsHelper.showSubtitleAppearanceSheet(act, host);
        }));
        content.addView(makeDrawerActionItem(act, "Reset Subtitle Position", false, v -> {
            host.resetSubtitlePosition();
            dismissRightDrawer(act, host);
            host.showHud("Subtitle Position Reset");
        }));

        backdrop.setVisibility(View.VISIBLE);
    }

    static void showEqualizerDrawer(PlayerActivity act, Host host) {
        FrameLayout backdrop = act.findViewById(R.id.rightDrawerBackdrop);
        LinearLayout content = act.findViewById(R.id.rightDrawerContent);
        if (backdrop == null || content == null) return;

        host.onOverlayDrawerOpened();
        content.removeAllViews();
        content.addView(makeDrawerTitle(act, "Equalizer & Boost"));

        PrefsManager prefs = host.getPrefs();
        int curBoost = host.getVolumeBoost();
        int[] boosts = {100, 125, 150, 175, 200};
        for (int b : boosts) {
            content.addView(makeRadioRow(act, "Volume " + b + "%", curBoost == b, v -> {
                host.setVolumeBoost(b);
                dismissRightDrawer(act, host);
                host.showHud("Volume: " + b + "%");
            }));
        }

        content.addView(makeDrawerDivider(act));

        int curEq = prefs.getEqPresetIndex();
        content.addView(makeRadioRow(act, "Flat (Off)", curEq == 0, v -> {
            prefs.setEqPresetIndex(0);
            host.applyEqualizer(null, 0);
            dismissRightDrawer(act, host);
            host.showHud("EQ: Flat");
        }));

        content.addView(makeRadioRow(act, "Bass Boost", curEq == -2, v -> {
            int bandCount = Math.max(10, MediaPlayer.Equalizer.getBandCount());
            float[] boost = {8f, 6.5f, 4.5f, 2f, 0f, 0f, 0f, 1f, 2f, 2f};
            MediaPlayer.Equalizer eq = MediaPlayer.Equalizer.create();
            eq.setPreAmp(12f);
            for (int i = 0; i < bandCount; i++) eq.setAmp(i, i < boost.length ? boost[i] : 0f);
            prefs.setEqPreAmp(12f);
            prefs.setEqBandAmps(boost);
            prefs.setEqPresetIndex(-2);
            host.applyEqualizer(eq, -2);
            dismissRightDrawer(act, host);
            host.showHud("EQ: Bass Boost");
        }));

        content.addView(makeRadioRow(act, "Vocal Clarity", curEq == -3, v -> {
            int bandCount = Math.max(10, MediaPlayer.Equalizer.getBandCount());
            float[] boost = {-2f, -1f, 0f, 2f, 4.5f, 6f, 6.5f, 5f, 4f, 3f};
            MediaPlayer.Equalizer eq = MediaPlayer.Equalizer.create();
            eq.setPreAmp(12f);
            for (int i = 0; i < bandCount; i++) eq.setAmp(i, i < boost.length ? boost[i] : 0f);
            prefs.setEqPreAmp(12f);
            prefs.setEqBandAmps(boost);
            prefs.setEqPresetIndex(-3);
            host.applyEqualizer(eq, -3);
            dismissRightDrawer(act, host);
            host.showHud("EQ: Vocal Clarity");
        }));

        content.addView(makeDrawerDivider(act));
        content.addView(makeDrawerActionItem(act, "Open Full 10-Band Equalizer", true, v -> {
            dismissRightDrawer(act, host);
            PlayerDialogsHelper.showEqualizerSheet(act, host);
        }));

        backdrop.setVisibility(View.VISIBLE);
    }

    static void showDecoderDrawer(PlayerActivity act, Host host) {
        FrameLayout backdrop = act.findViewById(R.id.rightDrawerBackdrop);
        LinearLayout content = act.findViewById(R.id.rightDrawerContent);
        if (backdrop == null || content == null) return;

        host.onOverlayDrawerOpened();
        content.removeAllViews();
        content.addView(makeDrawerTitle(act, "Decoder"));

        PrefsManager prefs = host.getPrefs();
        int curMode = host.getActiveDecoderMode();
        final boolean[] fileOnly = {false};

        String[] names = {
                "Auto (Recommended)",
                "HW (Hardware MediaCodec)",
                "HW+ (Enhanced Surface)",
                "SW (Software Decoding)"
        };
        for (int i = 0; i < names.length; i++) {
            final int m = i;
            content.addView(makeRadioRow(act, names[i], curMode == i, v -> {
                dismissRightDrawer(act, host);
                host.onDecoderSelected(m, fileOnly[0]);
            }));
        }

        content.addView(makeDrawerDivider(act));

        LinearLayout scopeRow = new LinearLayout(act);
        scopeRow.setOrientation(LinearLayout.HORIZONTAL);
        scopeRow.setGravity(Gravity.CENTER_VERTICAL);
        scopeRow.setMinimumHeight(UiHelper.dp(act, 40));
        CheckBox cbFileOnly = new CheckBox(act);
        cbFileOnly.setChecked(false);
        cbFileOnly.setButtonTintList(ColorStateList.valueOf(0xFF4DA3FF));
        cbFileOnly.setText("Apply to this file only");
        cbFileOnly.setTextColor(Color.WHITE);
        cbFileOnly.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        cbFileOnly.setOnCheckedChangeListener((b, chk) -> fileOnly[0] = chk);
        scopeRow.addView(cbFileOnly);
        content.addView(scopeRow);

        content.addView(makeSwitchRow(act, "Auto HW-to-SW fallback", prefs.isAutoHwToSwFallback(), chk -> {
            prefs.raw().edit().putBoolean("auto_hw_sw_fallback", chk).apply();
            host.showHud(chk ? "Auto fallback ON" : "Auto fallback OFF");
        }));

        content.addView(makeDrawerDivider(act));
        content.addView(makeDrawerActionItem(act, "Media & Codec Diagnostics", true, v -> {
            dismissRightDrawer(act, host);
            PlayerDialogsHelper.showDiagnosticsDialog(act, host);
        }));

        backdrop.setVisibility(View.VISIBLE);
    }

    static void showMoreDrawer(PlayerActivity act, Host host) {
        FrameLayout backdrop = act.findViewById(R.id.rightDrawerBackdrop);
        LinearLayout content = act.findViewById(R.id.rightDrawerContent);
        if (backdrop == null || content == null) return;

        host.onOverlayDrawerOpened();
        content.removeAllViews();

        GridLayout grid = new GridLayout(act);
        grid.setColumnCount(4);
        grid.setAlignmentMode(GridLayout.ALIGN_MARGINS);

        VideoItem cur = host.getCurrentItem();
        boolean isFav = cur != null && cur.path != null && host.getPrefs().isFavorite(cur.path);

        addGridMenuItem(act, grid, R.drawable.ic_playlist_play, "Playing Queue", false, 40, v -> {
            dismissRightDrawer(act, host);
            host.onQueueClicked();
        });
        addGridMenuItem(act, grid, R.drawable.ic_aspect_nexa, "Aspect Ratio", false, 40, v -> {
            dismissRightDrawer(act, host);
            PlayerDialogsHelper.showAspectRatioPicker(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_tune, "Display Settings", false, 40, v -> {
            dismissRightDrawer(act, host);
            PlayerDialogsHelper.showVideoAdjustSheet(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_fav, "Favourite", isFav, 40, v -> {
            dismissRightDrawer(act, host);
            host.onToggleFavouriteClicked();
        });
        addGridMenuItem(act, grid, R.drawable.ic_playlist, "Add To Playlist", false, 40, v -> {
            dismissRightDrawer(act, host);
            host.onAddToPlaylistClicked();
        });
        addGridMenuItem(act, grid, R.drawable.ic_info, "Information", false, 40, v -> {
            dismissRightDrawer(act, host);
            PlayerDialogsHelper.showDiagnosticsDialog(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_share, "Share", false, 40, v -> {
            dismissRightDrawer(act, host);
            host.onShareClicked();
        });
        addGridMenuItem(act, grid, R.drawable.ic_sleep, "Sleep Timer", false, 40, v -> {
            dismissRightDrawer(act, host);
            PlayerDialogsHelper.showSleepTimerSheet(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_customize, "Customize Layout", false, 40, v -> {
            dismissRightDrawer(act, host);
            PlayerDialogsHelper.showCustomizeControlsLayoutSheet(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_settings, "Quick Tools", false, 40, v -> {
            dismissRightDrawer(act, host);
            showCustomizeQuickToolsSheet(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_decoder, "Decoder", false, 40, v -> {
            showDecoderDrawer(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_more, "More", false, 40, v -> {
            dismissRightDrawer(act, host);
            act.startActivity(new android.content.Intent(act, SettingsActivity.class));
        });

        content.addView(grid);
        content.addView(makeDrawerDivider(act));

        content.addView(makeSwitchRow(act, "Video Display", host.isVideoDisplayEnabled(), host::setVideoDisplayEnabled));
        content.addView(makeSwitchRow(act, "Shortcuts", host.areShortcutsEnabled(), host::setShortcutsEnabled));

        backdrop.setVisibility(View.VISIBLE);
    }

    static void showPortraitThreeDotGrid(PlayerActivity act, Host host) {
        FrameLayout backdrop = act.findViewById(R.id.portraitMenuBackdrop);
        GridLayout grid = act.findViewById(R.id.portraitMenuGrid);
        if (backdrop == null || grid == null) return;

        host.onOverlayDrawerOpened();
        grid.removeAllViews();

        VideoItem cur = host.getCurrentItem();
        boolean isFav = cur != null && cur.path != null && host.getPrefs().isFavorite(cur.path);

        addGridMenuItem(act, grid, R.drawable.ic_audio, "Audio Track", false, 48, v -> {
            dismissPortraitGrid(act, host);
            PlayerDialogsHelper.showTrackDialog(act, host, true);
        });
        addGridMenuItem(act, grid, R.drawable.ic_sub, "Subtitle", false, 48, v -> {
            dismissPortraitGrid(act, host);
            PlayerDialogsHelper.showTrackDialog(act, host, false);
        });
        addGridMenuItem(act, grid, R.drawable.ic_playlist_play, "Playing\nQueue", false, 48, v -> {
            dismissPortraitGrid(act, host);
            host.onQueueClicked();
        });
        addGridMenuItem(act, grid, R.drawable.ic_aspect_nexa, "Aspect Ratio", false, 48, v -> {
            dismissPortraitGrid(act, host);
            PlayerDialogsHelper.showAspectRatioPicker(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_tune, "Display\nSettings", false, 48, v -> {
            dismissPortraitGrid(act, host);
            PlayerDialogsHelper.showVideoAdjustSheet(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_fav, "Favourite", isFav, 48, v -> {
            dismissPortraitGrid(act, host);
            host.onToggleFavouriteClicked();
        });
        addGridMenuItem(act, grid, R.drawable.ic_playlist, "Add To\nPlaylist", false, 48, v -> {
            dismissPortraitGrid(act, host);
            host.onAddToPlaylistClicked();
        });
        addGridMenuItem(act, grid, R.drawable.ic_info, "Information", false, 48, v -> {
            dismissPortraitGrid(act, host);
            PlayerDialogsHelper.showDiagnosticsDialog(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_share, "Share", false, 48, v -> {
            dismissPortraitGrid(act, host);
            host.onShareClicked();
        });
        addGridMenuItem(act, grid, R.drawable.ic_sleep, "Sleep Timer", false, 48, v -> {
            dismissPortraitGrid(act, host);
            PlayerDialogsHelper.showSleepTimerSheet(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_customize, "Customize\nLayout", false, 48, v -> {
            dismissPortraitGrid(act, host);
            PlayerDialogsHelper.showCustomizeControlsLayoutSheet(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_settings, "Quick\nTools", false, 48, v -> {
            dismissPortraitGrid(act, host);
            showCustomizeQuickToolsSheet(act, host);
        });
        addGridMenuItem(act, grid, R.drawable.ic_more, "More", false, 48, v -> {
            dismissPortraitGrid(act, host);
            act.startActivity(new android.content.Intent(act, SettingsActivity.class));
        });

        backdrop.setVisibility(View.VISIBLE);
    }

    static boolean isAnyOverlayOpen(PlayerActivity act) {
        View r = act.findViewById(R.id.rightDrawerBackdrop);
        View p = act.findViewById(R.id.portraitMenuBackdrop);
        return (r != null && r.getVisibility() == View.VISIBLE)
                || (p != null && p.getVisibility() == View.VISIBLE);
    }

    static void dismissAllOverlays(PlayerActivity act, Host host) {
        dismissRightDrawer(act, host);
        dismissPortraitGrid(act, host);
    }

    static void dismissRightDrawer(PlayerActivity act, Host host) {
        View backdrop = act.findViewById(R.id.rightDrawerBackdrop);
        if (backdrop != null && backdrop.getVisibility() == View.VISIBLE) {
            backdrop.setVisibility(View.GONE);
            host.onOverlayDrawerClosed();
        }
    }

    static void dismissPortraitGrid(PlayerActivity act, Host host) {
        View backdrop = act.findViewById(R.id.portraitMenuBackdrop);
        if (backdrop != null && backdrop.getVisibility() == View.VISIBLE) {
            backdrop.setVisibility(View.GONE);
            host.onOverlayDrawerClosed();
        }
    }

    // --- UI WIDGET BUILDERS ---

    private static TextView makeDrawerTitle(PlayerActivity act, String title) {
        TextView tv = new TextView(act);
        tv.setText(title);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setShadowLayer(4f, 0f, 1.5f, 0xE6000000);
        tv.setPadding(0, 0, 0, UiHelper.dp(act, 14));
        return tv;
    }

    private static View makeRadioRow(PlayerActivity act, String label, boolean selected, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiHelper.dp(act, 40));
        row.setPadding(0, UiHelper.dp(act, 5), 0, UiHelper.dp(act, 5));

        FrameLayout ring = new FrameLayout(act);
        int sz = UiHelper.dp(act, 18);
        GradientDrawable outer = new GradientDrawable();
        outer.setShape(GradientDrawable.OVAL);
        outer.setStroke(UiHelper.dp(act, 2), selected ? 0xFF4DA3FF : 0xFF7E8696);
        ring.setBackground(outer);

        if (selected) {
            View dot = new View(act);
            GradientDrawable inner = new GradientDrawable();
            inner.setShape(GradientDrawable.OVAL);
            inner.setColor(0xFF4DA3FF);
            dot.setBackground(inner);
            int dSz = UiHelper.dp(act, 8);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dSz, dSz, Gravity.CENTER);
            ring.addView(dot, dlp);
        }

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(sz, sz);
        rlp.setMarginEnd(UiHelper.dp(act, 12));
        row.addView(ring, rlp);

        TextView tv = new TextView(act);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setMaxLines(2);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setShadowLayer(4f, 0f, 1.5f, 0xE6000000);
        row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));

        row.setOnClickListener(click);
        return row;
    }

    private static View makeDrawerDivider(PlayerActivity act) {
        View v = new View(act);
        v.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiHelper.dp(act, 1));
        lp.setMargins(0, UiHelper.dp(act, 12), 0, UiHelper.dp(act, 12));
        v.setLayoutParams(lp);
        return v;
    }

    private static View makeDrawerActionItem(PlayerActivity act, String text, boolean bright, View.OnClickListener click) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextColor(bright ? Color.WHITE : 0xFFA6ABB3);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        tv.setMinimumHeight(UiHelper.dp(act, 38));
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setShadowLayer(4f, 0f, 1.5f, 0xE6000000);
        tv.setOnClickListener(click);
        return tv;
    }

    private static TextView makeStepperValueView(PlayerActivity act, String initText) {
        TextView tv = new TextView(act);
        tv.setText(initText);
        tv.setTextColor(0xFF4DA3FF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        tv.setMinWidth(UiHelper.dp(act, 46));
        return tv;
    }

    private static View makeInlineStepperRow(
            PlayerActivity act,
            String label,
            TextView valueTv,
            View.OnClickListener minusClick,
            View.OnClickListener plusClick,
            View.OnClickListener resetClick) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiHelper.dp(act, 40));

        TextView tvLbl = new TextView(act);
        tvLbl.setText(label);
        tvLbl.setTextColor(Color.WHITE);
        tvLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tvLbl.setShadowLayer(4f, 0f, 1.5f, 0xE6000000);
        row.addView(tvLbl, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView btnM = makeMiniCircleStep(act, "-", minusClick);
        row.addView(btnM);
        valueTv.setOnClickListener(resetClick);
        row.addView(valueTv);
        TextView btnP = makeMiniCircleStep(act, "+", plusClick);
        row.addView(btnP);
        return row;
    }

    private static TextView makeMiniCircleStep(PlayerActivity act, String sym, View.OnClickListener click) {
        TextView tv = new TextView(act);
        tv.setText(sym);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0x26FFFFFF);
        tv.setBackground(bg);
        int sz = UiHelper.dp(act, 28);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
        tv.setLayoutParams(lp);
        tv.setOnClickListener(click);
        return tv;
    }

    private static View makeSwitchRow(
            PlayerActivity act, String label, boolean checked, java.util.function.Consumer<Boolean> onToggle) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiHelper.dp(act, 40));

        TextView tv = new TextView(act);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tv.setShadowLayer(4f, 0f, 1.5f, 0xE6000000);
        row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));

        Switch sw = new Switch(act);
        sw.setChecked(checked);
        sw.setThumbTintList(ColorStateList.valueOf(checked ? 0xFF398BFF : 0xFFE4E7EE));
        sw.setTrackTintList(ColorStateList.valueOf(checked ? 0x73398BFF : 0x33FFFFFF));
        sw.setOnCheckedChangeListener((b, chk) -> {
            sw.setThumbTintList(ColorStateList.valueOf(chk ? 0xFF398BFF : 0xFFE4E7EE));
            sw.setTrackTintList(ColorStateList.valueOf(chk ? 0x73398BFF : 0x33FFFFFF));
            onToggle.accept(chk);
        });
        row.addView(sw);
        return row;
    }

    private static void addGridMenuItem(
            PlayerActivity act,
            GridLayout grid,
            int iconRes,
            String label,
            boolean redDot,
            int circleDp,
            View.OnClickListener click) {
        LinearLayout cell = new LinearLayout(act);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(UiHelper.dp(act, 3), UiHelper.dp(act, 6), UiHelper.dp(act, 3), UiHelper.dp(act, 8));

        FrameLayout circleWrap = new FrameLayout(act);
        int sz = UiHelper.dp(act, circleDp);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(sz, sz);

        ImageView iv = new ImageView(act);
        iv.setBackgroundResource(R.drawable.bg_player_more_circle);
        int pad = UiHelper.dp(act, circleDp >= 48 ? 13 : 10);
        iv.setPadding(pad, pad, pad, pad);
        iv.setImageResource(iconRes);
        iv.setImageTintList(ColorStateList.valueOf(redDot ? 0xFFEA4335 : Color.WHITE));
        circleWrap.addView(iv, clp);

        if (redDot) {
            View dot = new View(act);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(0xFFEA4335);
            dot.setBackground(d);
            int dsz = UiHelper.dp(act, 8);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dsz, dsz, Gravity.TOP | Gravity.END);
            circleWrap.addView(dot, dlp);
        }

        LinearLayout.LayoutParams cwLp = new LinearLayout.LayoutParams(sz, sz);
        cwLp.gravity = Gravity.CENTER_HORIZONTAL;
        cell.addView(circleWrap, cwLp);

        TextView tv = new TextView(act);
        tv.setText(label);
        tv.setTextColor(0xF2FFFFFF);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, circleDp >= 48 ? 11.5f : 10.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        tv.setMaxLines(2);
        tv.setShadowLayer(3f, 0f, 1f, 0xE6000000);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = UiHelper.dp(act, 5);
        cell.addView(tv, tlp);

        GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
        glp.width = 0;
        glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        cell.setLayoutParams(glp);
        cell.setOnClickListener(click);
        grid.addView(cell);
    }

    private static String formatSyncSec(long delayMs) {
        float sec = delayMs / 1000f;
        return (sec > 0.01f ? "+" : "") + String.format(Locale.US, "%.1fs", sec);
    }
}
