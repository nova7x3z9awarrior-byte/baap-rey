package com.nexaplay.video;

import android.app.Dialog;
import android.app.PictureInPictureParams;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.Rational;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.ScaleGestureDetector;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import org.videolan.libvlc.LibVLC;
import org.videolan.libvlc.Media;
import org.videolan.libvlc.MediaPlayer;
import org.videolan.libvlc.interfaces.IMedia;
import org.videolan.libvlc.interfaces.IVLCVout;
import org.videolan.libvlc.util.VLCVideoLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PlayerActivity extends AppCompatActivity implements PlayerOverlayHelper.Host {
    private LibVLC mLibVLC;
    private MediaPlayer mMediaPlayer;
    private IMedia mCurrentMedia;
    private VLCVideoLayout mVideoLayout;
    private PrefsManager prefs;
    private VaultManager vaultManager;

    private RelativeLayout controlsOverlay, lockOverlay;
    private LinearLayout topArea, topHudPill, seekHudContainer, topRightActions, seekBarRow;
    private LinearLayout btnStartOver, bottomControls, quickToolsRow, quickToolsExtraRow;
    private android.widget.HorizontalScrollView quickToolsScroll;
    private View nightOverlay, quickToolsContainer, rightDrawerBackdrop, rightDrawerScroll, portraitMenuBackdrop, portraitMenuPanel;
    private SubtitleOverlayView subtitleOverlay;
    private TextView tvTitle, tvCurrentTime, tvRemainingTime, tvGestureHud, tvFastBadge, tvAbBadge;
    private TextView tvTopHudPercent, tvSeekTarget, tvSeekDelta, tvLeftSeekHud, tvRightSeekHud, btnDecoderMode;
    private ImageView btnPlayPause, btnLockScreen, btnUnlock, ivTopHudIcon, btnPip;
    private ImageView btnPrevVideo, btnNextVideo, btnFullscreen, btnTopAudio, btnTopSub, btnTopPlayerMore, btnQuickToolsArrow;
    private SeekBar seekBar;

    private boolean isLocked = false, kidsLock = false, isBgPlay = false, isNightMode = false, isMirrored = false;
    private boolean isMuted = false, isDraggingSeek = false, isSwipeSeeking = false, isLongPressing = false, pendingResumeApplied = false;
    private boolean sleepAtEnd = false, sleepAtQueueEnd = false, launchedFromResume = false;
    private boolean isModalOpen = false, hasStartedPlayback = false, volumeRampDone = false, surfacesCreated = false;
    private boolean mediaPlayingEventReceived = false, resumeSeekPending = false, startOverAvailable = false;
    private boolean voutReceived = false, fallbackAttempted = false, autoLangApplied = false;
    private boolean isPausedByUser = false, videoDisplayEnabled = true, shortcutsEnabled = true;
    private boolean pausedByTransientFocus = false, isEnded = false, quickToolsExpanded = false;
    private volatile boolean isVolumeRamping = false;
    private boolean hasAudioFocus = false, usedStartTimeOption = false;
    private boolean leftToBackground = false, resumeAfterBackground = false, pendingPausedFrameRefresh = false;
    private long backgroundSavedPosMs = -1L;
    private int lastAppliedEqHash = Integer.MIN_VALUE;
    private float quickToolsSlideFrac = 0f;
    private int quickToolsExtraFullW = 0;
    private android.animation.ValueAnimator quickToolsAnim;
    private volatile boolean seekAudioWaitingConverge = false;
    private int modalToken = 0, seekAudioToken = 0, pausePlaySeq = 0, lastTopInset = 0, lastBottomInset = 0, lastLeftInset = 0, lastRightInset = 0;
    private long pendingResumeMs = 0, audioDelayMs = 0, subDelayMs = 0, totalLen = 0;
    private long lastSwitchAtMs = 0, dblTapAccumMs = 0, dblTapExpireAt = 0;
    private long seekAudioWaitTargetMs = -1L, seekAudioDispatchedAtMs = 0L, lastDragSeekDispatchMs = 0L;
    private int dblTapDir = 0, playbackSeq = 0, subSpeedPercent = 100;
    private int decoderMode = 0, activeDecoder = 0, repeatMode = 0, ratioMode = 0, volumeBoost = 100, eqPresetIndex = 0, videoRotationDeg = 0;
    private float zoomScale = 1.0f, currentSpeed = 1.0f;
    private File tempVaultFile = null, tempSubFile = null, tempAudioFile = null, tempIntentVideoFile = null;
    private VideoItem activeVaultItem = null;
    private MediaProbeHelper.ProbeInfo currentProbe = null;
    private List<SubtitleCueParser.Cue> activeExternalCues = null;
    private String externalSubtitleName = null;
    private boolean usingExternalSubtitle = false;
    private PreloadedSubtitles lastPreloadedSubs = null;

    private static final class PreloadedSubtitles {
        final ArrayList<File> files;
        @Nullable final File primaryFile;
        @Nullable final List<SubtitleCueParser.Cue> primaryCues;
        PreloadedSubtitles(ArrayList<File> files, @Nullable File primaryFile, @Nullable List<SubtitleCueParser.Cue> primaryCues) {
            this.files = files;
            this.primaryFile = primaryFile;
            this.primaryCues = primaryCues;
        }
    }

    private static final class RestoreContext {
        final long posMs;
        final boolean autoPlay;
        final int ratioMode;
        final float zoomScale;
        final int rotationDeg;
        final boolean mirrored;
        final long audioDelayMs;
        final long subDelayMs;
        final boolean startOverAvailable;
        final int forcedDecoder;
        @Nullable final List<SubtitleCueParser.Cue> externalCues;
        @Nullable final String externalSubtitleName;
        final boolean usingExternalSubtitle;
        @Nullable final PreloadedSubtitles preloadedSubs;

        RestoreContext(long posMs, boolean autoPlay, int ratioMode, float zoomScale, int rotationDeg,
                       boolean mirrored, long audioDelayMs, long subDelayMs, boolean startOverAvailable,
                       int forcedDecoder, @Nullable List<SubtitleCueParser.Cue> externalCues,
                       @Nullable String externalSubtitleName, boolean usingExternalSubtitle,
                       @Nullable PreloadedSubtitles preloadedSubs) {
            this.posMs = posMs;
            this.autoPlay = autoPlay;
            this.ratioMode = ratioMode;
            this.zoomScale = zoomScale;
            this.rotationDeg = rotationDeg;
            this.mirrored = mirrored;
            this.audioDelayMs = audioDelayMs;
            this.subDelayMs = subDelayMs;
            this.startOverAvailable = startOverAvailable;
            this.forcedDecoder = forcedDecoder;
            this.externalCues = externalCues;
            this.externalSubtitleName = externalSubtitleName;
            this.usingExternalSubtitle = usingExternalSubtitle;
            this.preloadedSubs = preloadedSubs;
        }
    }

    private AudioManager.OnAudioFocusChangeListener focusListener;
    private MediaSession mediaSession;
    private boolean noisyReceiverRegistered = false;
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent != null ? intent.getAction() : null)) {
                if (prefs != null && prefs.isPauseOnNoisy() && mMediaPlayer != null && mMediaPlayer.isPlaying()) {
                    pausePlayback();
                    showHud("Headphones disconnected — Paused");
                }
            }
        }
    };

    private final ExecutorService playerBgExec = Executors.newSingleThreadExecutor();
    private final Handler volumeRampHandler = new Handler(Looper.getMainLooper());
    private final Handler seekVolumeHandler = new Handler(Looper.getMainLooper());
    private final SeekCoordinator seekCoordinator = new SeekCoordinator();
    private Runnable pendingPlayStartRun = null;
    private Runnable pendingPausedFramePauseRun = null;
    private final Runnable seekFlushRun = this::flushPendingSeek;
    private final Runnable hwFallbackWatchdogRun = this::checkHwFallbackWatchdog;

    private final IVLCVout.Callback vlcVoutCallback = new IVLCVout.Callback() {
        @Override public void onSurfacesCreated(IVLCVout vlcVout) {
            surfacesCreated = true;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || mMediaPlayer == null) return;
                if (mVideoLayout != null && mVideoLayout.getWidth() > 0 && mVideoLayout.getHeight() > 0) {
                    mMediaPlayer.getVLCVout().setWindowSize(mVideoLayout.getWidth(), mVideoLayout.getHeight());
                    mMediaPlayer.updateVideoSurfaces();
                    applyRatioMode();
                    applyVideoTransform();
                }
                if (pendingPlayStartRun != null) {
                    pendingPlayStartRun.run();
                } else if (hasStartedPlayback && leftToBackground) {
                    handleSurfacesRestoredFromBackground();
                }
            });
        }

        @Override public void onSurfacesDestroyed(IVLCVout vlcVout) {
            surfacesCreated = false;
        }
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable hideUnlockRun = () -> {
        if (!isFinishing() && !isDestroyed() && btnUnlock != null && isLocked) {
            btnUnlock.setVisibility(View.GONE);
        }
    };
    private final Runnable hideStartOverRun = () -> hideStartOverPill(true);
    private final Runnable hideRun = () -> {
        if (!isFinishing() && !isDestroyed() && !isModalOpen && controlsOverlay != null && mMediaPlayer != null && mMediaPlayer.isPlaying()) {
            controlsOverlay.animate().cancel();
            controlsOverlay.setAlpha(1f);
            controlsOverlay.setVisibility(View.GONE);
            collapseQuickTools(false);
            updateStartOverPosition(true);
            updateSubtitleHudClearanceForState(false, true);
            hideSystemUI();
        }
    };
    private final Runnable hideHudRun = () -> {
        if (!isDestroyed()) {
            topHudPill.setVisibility(View.GONE);
            seekHudContainer.setVisibility(View.GONE);
            tvGestureHud.setVisibility(View.GONE);
            tvLeftSeekHud.setVisibility(View.GONE);
            tvRightSeekHud.setVisibility(View.GONE);
        }
    };
    private final Runnable sleepStopRun = () -> {
        if (mMediaPlayer != null && mMediaPlayer.isPlaying()) {
            pausePlayback();
        }
        if (prefs != null && prefs.getSleepTimerAction() == 1) {
            finish();
        } else {
            showHud("Sleep Timer Paused Playback");
            showControls();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = new PrefsManager(this);
        applyInitialLaunchOrientation(getIntent());
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        setContentView(R.layout.activity_player);

        vaultManager = new VaultManager(this);
        decoderMode = prefs.getDecoderMode();
        volumeBoost = prefs.getDefaultVolumeBoost();
        eqPresetIndex = prefs.getEqPresetIndex();
        isBgPlay = prefs.isBgAudioDefault() || PlaylistHolder.startInBg;
        currentSpeed = prefs.getDefaultSpeed();
        if (prefs.isKidLockDefault()) {
            isLocked = true;
            kidsLock = true;
        }

        mVideoLayout = findViewById(R.id.vlcVideoLayout);
        nightOverlay = findViewById(R.id.nightOverlay);
        subtitleOverlay = findViewById(R.id.subtitleOverlay);
        controlsOverlay = findViewById(R.id.controlsOverlay);
        lockOverlay = findViewById(R.id.lockOverlay);
        topArea = findViewById(R.id.topArea);
        topRightActions = findViewById(R.id.topRightActions);
        topHudPill = findViewById(R.id.topHudPill);
        tvTopHudPercent = findViewById(R.id.tvTopHudPercent);
        ivTopHudIcon = findViewById(R.id.ivTopHudIcon);
        seekHudContainer = findViewById(R.id.seekHudContainer);
        tvSeekTarget = findViewById(R.id.tvSeekTarget);
        tvSeekDelta = findViewById(R.id.tvSeekDelta);
        tvLeftSeekHud = findViewById(R.id.tvLeftSeekHud);
        tvRightSeekHud = findViewById(R.id.tvRightSeekHud);
        tvTitle = findViewById(R.id.tvPlayerTitle);
        tvCurrentTime = findViewById(R.id.tvCurrentTime);
        tvRemainingTime = findViewById(R.id.tvRemainingTime);
        tvGestureHud = findViewById(R.id.tvGestureHud);
        tvFastBadge = findViewById(R.id.tvFastBadge);
        tvAbBadge = findViewById(R.id.tvAbBadge);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnLockScreen = findViewById(R.id.btnLockScreen);
        btnUnlock = findViewById(R.id.btnUnlock);
        btnStartOver = findViewById(R.id.btnStartOver);
        bottomControls = findViewById(R.id.bottomControls);
        seekBarRow = findViewById(R.id.seekBarRow);
        btnPrevVideo = findViewById(R.id.btnPrevVideo);
        btnNextVideo = findViewById(R.id.btnNextVideo);
        btnFullscreen = findViewById(R.id.btnFullscreen);
        btnPip = findViewById(R.id.btnPip);
        btnTopAudio = findViewById(R.id.btnTopAudio);
        btnTopSub = findViewById(R.id.btnTopSub);
        btnDecoderMode = findViewById(R.id.btnDecoderMode);
        btnTopPlayerMore = findViewById(R.id.btnTopPlayerMore);
        quickToolsContainer = findViewById(R.id.quickToolsContainer);
        quickToolsScroll = findViewById(R.id.quickToolsScroll);
        quickToolsRow = findViewById(R.id.quickToolsRow);
        quickToolsExtraRow = findViewById(R.id.quickToolsExtraRow);
        btnQuickToolsArrow = findViewById(R.id.btnQuickToolsArrow);
        rightDrawerBackdrop = findViewById(R.id.rightDrawerBackdrop);
        rightDrawerScroll = findViewById(R.id.rightDrawerScroll);
        portraitMenuBackdrop = findViewById(R.id.portraitMenuBackdrop);
        portraitMenuPanel = findViewById(R.id.portraitMenuPanel);
        seekBar = findViewById(R.id.seekBar);
        if (btnStartOver != null) {
            btnStartOver.bringToFront();
        }
        if (subtitleOverlay != null) {
            subtitleOverlay.attachPrefs(prefs, new SubtitleOverlayView.Listener() {
                @Override public void onSubtitleSizePinched(int newSizeSp) {
                    showHud("Subtitle Size: " + newSizeSp + "sp");
                }
                @Override public void onSubtitlePositionChanged(float xNorm, float yNorm) {}
                @Override public void onSubtitleTapped() {
                    handleSingleTapSurface();
                }
            });
        }
        if (bottomControls != null) {
            bottomControls.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE
                        && ((b - t) != (ob - ot) || t != ot)) {
                    updateSubtitleHudClearance(false);
                }
            });
        }
        if (seekBar != null) {
            seekBar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE
                        && ((b - t) != (ob - ot) || t != ot)) {
                    updateSubtitleHudClearance(false);
                }
            });
        }

        tvFastBadge.setTextColor(0xFF669DF6);
        if (tvAbBadge != null) tvAbBadge.setVisibility(View.GONE);
        seekBar.setProgressTintList(ColorStateList.valueOf(0xFF398BFF));
        seekBar.setThumbTintList(ColorStateList.valueOf(0xFF398BFF));

        WindowInsetsControllerCompat ic = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (ic != null) {
            ic.setAppearanceLightStatusBars(false);
            ic.setAppearanceLightNavigationBars(false);
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        View rootView = controlsOverlay.getParent() instanceof View ? (View) controlsOverlay.getParent() : controlsOverlay;
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets sys = insets.getInsetsIgnoringVisibility(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            lastTopInset = sys.top;
            lastBottomInset = sys.bottom;
            lastLeftInset = sys.left;
            lastRightInset = sys.right;

            if (topArea != null) {
                topArea.setPadding(sys.left, Math.max(UiHelper.dp(this, 8), sys.top + UiHelper.dp(this, 2)), sys.right, 0);
            }
            int lockMarginStart = sys.left + UiHelper.dp(this, 16);
            int lockMarginBottom = sys.bottom + UiHelper.dp(this, 12);
            if (bottomControls != null) {
                int hPad = UiHelper.dp(this, 12);
                int bPad = lockMarginBottom + getResources().getDimensionPixelSize(R.dimen.player_bottom_controls_padding_bottom);
                bottomControls.setPadding(sys.left + hPad, 0, sys.right + hPad, bPad);
            }
            if (btnUnlock != null && btnUnlock.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams ulp = (RelativeLayout.LayoutParams) btnUnlock.getLayoutParams();
                ulp.setMarginStart(lockMarginStart);
                ulp.bottomMargin = lockMarginBottom;
                btnUnlock.setLayoutParams(ulp);
            }
            if (btnStartOver != null && btnStartOver.getLayoutParams() instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams slp = (RelativeLayout.LayoutParams) btnStartOver.getLayoutParams();
                slp.setMarginStart(sys.left + UiHelper.dp(this, 16));
                slp.bottomMargin = sys.bottom + UiHelper.dp(this, 18);
                btnStartOver.setLayoutParams(slp);
            }
            if (rightDrawerScroll != null) {
                rightDrawerScroll.setPadding(0, Math.max(UiHelper.dp(this, 12), sys.top), Math.min(sys.right, UiHelper.dp(this, 18)), Math.max(UiHelper.dp(this, 12), sys.bottom));
            }
            if (portraitMenuPanel != null) {
                portraitMenuPanel.setPadding(sys.left + UiHelper.dp(this, 8), UiHelper.dp(this, 24), sys.right + UiHelper.dp(this, 8), sys.bottom + UiHelper.dp(this, 22));
            }
            if (topHudPill != null) {
                ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) topHudPill.getLayoutParams();
                int desiredTop = Math.max(UiHelper.dp(this, 16), sys.top + UiHelper.dp(this, 4));
                if (lp.topMargin != desiredTop) {
                    lp.topMargin = desiredTop;
                    topHudPill.setLayoutParams(lp);
                }
            }
            applyOrientationHudLayout();
            applyResponsivePlayerPanelLayout();
            updateSubtitleHudClearance(false);
            return insets;
        });
        hideControlsImmediately();

        handleLaunchIntent(getIntent());

        if (!createVlcEngine()) {
            finish();
            return;
        }

        setupMediaSession();
        registerNoisyReceiver();
        updateBgPlayTint();
        setupButtons();
        applyControlCustomizations();
        applyOrientationHudLayout();
        applyResponsivePlayerPanelLayout();
        setupGestures();

        if (prefs.isAudioFocus()) {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                focusListener = fc -> {
                    if (fc == AudioManager.AUDIOFOCUS_LOSS) {
                        hasAudioFocus = false;
                        pausedByTransientFocus = false;
                        if (mMediaPlayer != null && mMediaPlayer.isPlaying()) {
                            pausePlayback();
                        }
                    } else if (fc == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        if (mMediaPlayer != null && mMediaPlayer.isPlaying()) {
                            pausedByTransientFocus = true;
                            pausePlayback();
                        }
                    } else if (fc == AudioManager.AUDIOFOCUS_GAIN) {
                        hasAudioFocus = true;
                        if (pausedByTransientFocus) {
                            pausedByTransientFocus = false;
                            if (mMediaPlayer != null && isPausedByUser && !leftToBackground) {
                                resumePlayback();
                            }
                        }
                    }
                };
                int afRes = am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
                hasAudioFocus = (afRes == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            }
        }

        if (isLocked) {
            hideControlsImmediately();
            hideStartOverPill(false);
            showUnlockBtnTemporarily();
        }

        playCurrentIndex();
    }

    private ArrayList<String> buildLibVlcOptions() {
        ArrayList<String> opts = new ArrayList<>();
        int aout = prefs.getAudioOutputMode();
        if (aout == 1) {
            opts.add("--aout=opensles");
        } else {
            opts.add("--aout=android_audiotrack");
        }
        opts.add("--file-caching=500");
        opts.add("--network-caching=800");
        opts.add("--input-fast-seek");
        opts.add("--no-stats");
        opts.add("--no-video-title-show");
        opts.add("--subsdec-encoding=" + prefs.getSubEncoding());
        if (prefs.isStereoMono()) opts.add("--stereo-mode=4");
        if (prefs.isSwAudioDecoder()) opts.add("--no-spdif");

        // Subtitle Styling
        opts.add("--freetype-fontsize=" + prefs.getSubSize());
        opts.add("--freetype-color=" + prefs.getSubColor());
        opts.add("--freetype-background-color=0");
        opts.add("--freetype-background-opacity=" + prefs.getSubBgOpacity());
        opts.add("--freetype-outline-thickness=" + prefs.getSubOutlineThickness());
        opts.add("--freetype-shadow-opacity=" + (prefs.isSubShadowEnabled() ? 160 : 0));
        if (prefs.isSubBold()) opts.add("--freetype-bold");
        opts.add("--sub-margin=" + prefs.getSubBottomMargin());

        // Preferred Languages
        String alang = prefs.getPreferredAudioLang().trim();
        if (!alang.isEmpty()) opts.add("--audio-language=" + alang);
        String slang = prefs.getPreferredSubLang().trim();
        if (!slang.isEmpty()) opts.add("--sub-language=" + slang);

        // Video Filters (only attached when user requests non-default adjustments / deinterlace)
        boolean hasColor = Math.abs(prefs.getVideoBrightness() - 1.0f) > 0.02f
                || Math.abs(prefs.getVideoContrast() - 1.0f) > 0.02f
                || Math.abs(prefs.getVideoSaturation() - 1.0f) > 0.02f
                || Math.abs(prefs.getVideoHue()) > 1.0f
                || Math.abs(prefs.getVideoGamma() - 1.0f) > 0.02f;
        if (hasColor) {
            opts.add("--video-filter=adjust");
            opts.add("--brightness=" + String.format(Locale.US, "%.2f", prefs.getVideoBrightness()));
            opts.add("--contrast=" + String.format(Locale.US, "%.2f", prefs.getVideoContrast()));
            opts.add("--saturation=" + String.format(Locale.US, "%.2f", prefs.getVideoSaturation()));
            opts.add("--hue=" + String.format(Locale.US, "%.0f", prefs.getVideoHue()));
            opts.add("--gamma=" + String.format(Locale.US, "%.2f", prefs.getVideoGamma()));
        }
        int deint = prefs.getDeinterlaceMode();
        if (deint == 1) opts.add("--deinterlace=-1");
        else if (deint == 2) opts.add("--deinterlace=1");
        return opts;
    }

    private boolean createVlcEngine() {
        try {
            lastAppliedEqHash = Integer.MIN_VALUE;
            mLibVLC = new LibVLC(this, buildLibVlcOptions());
            mMediaPlayer = new MediaPlayer(mLibVLC);
            mMediaPlayer.getVLCVout().addCallback(vlcVoutCallback);
            mMediaPlayer.attachViews(mVideoLayout, null, true, false);
            mVideoLayout.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int newW = r - l, newH = b - t;
                if (newW != (or - ol) || newH != (ob - ot)) {
                    if (mMediaPlayer != null && surfacesCreated) {
                        if (newW > 0 && newH > 0) {
                            mMediaPlayer.getVLCVout().setWindowSize(newW, newH);
                        }
                        mMediaPlayer.updateVideoSurfaces();
                        if (ratioMode == 7 && newW > 0 && newH > 0) {
                            mMediaPlayer.setAspectRatio(newW + ":" + newH);
                        }
                        applyVideoTransform();
                    }
                    if (pendingPlayStartRun != null) {
                        pendingPlayStartRun.run();
                    } else if (hasStartedPlayback && leftToBackground && surfacesCreated && newW > 0 && newH > 0) {
                        handleSurfacesRestoredFromBackground();
                    }
                }
            });
            return true;
        } catch (Throwable t) {
            Toast.makeText(this, "Player error: " + t.getMessage(), Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private void rebuildLibVlcAndResume(String hudNotice) {
        if (PlaylistHolder.currentList == null || PlaylistHolder.currentList.isEmpty()) return;
        long savedPos = mMediaPlayer != null
                ? seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime())
                : 0L;
        playbackSeq++;
        pendingPlayStartRun = null;
        surfacesCreated = false;
        handler.removeCallbacks(hwFallbackWatchdogRun);
        volumeRampHandler.removeCallbacksAndMessages(null);
        seekVolumeHandler.removeCallbacksAndMessages(null);

        try {
            if (mMediaPlayer != null) {
                mMediaPlayer.setVolume(0);
                mMediaPlayer.stop();
                mMediaPlayer.getVLCVout().removeCallback(vlcVoutCallback);
                if (mMediaPlayer.getVLCVout().areViewsAttached()) {
                    mMediaPlayer.detachViews();
                }
                mMediaPlayer.release();
                mMediaPlayer = null;
            }
            if (mCurrentMedia != null) {
                mCurrentMedia.release();
                mCurrentMedia = null;
            }
            if (mLibVLC != null) {
                mLibVLC.release();
                mLibVLC = null;
            }
        } catch (Exception ignored) {}
        hasStartedPlayback = false;
        if (!createVlcEngine()) {
            finish();
            return;
        }
        VideoItem cur = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
        if (savedPos > 1000L && !cur.isVaultItem && cur.path != null) {
            prefs.savePosition(cur.path, savedPos);
        }
        playCurrentIndex();
        if (savedPos > 1000L) {
            pendingResumeMs = savedPos;
            pendingResumeApplied = false;
        }
        if (hudNotice != null && !hudNotice.isEmpty()) showHud(hudNotice);
    }

    private void setupMediaSession() {
        try {
            mediaSession = new MediaSession(this, "SuiiPlayerSession");
            mediaSession.setCallback(new MediaSession.Callback() {
                @Override public void onPlay() {
                    if (mMediaPlayer != null && !mMediaPlayer.isPlaying()) {
                        resumePlayback();
                    }
                }
                @Override public void onPause() {
                    if (mMediaPlayer != null && mMediaPlayer.isPlaying()) {
                        pausePlayback();
                    }
                }
                @Override public void onSkipToNext() { switchNextVideo(); }
                @Override public void onSkipToPrevious() { switchPrevVideo(); }
                @Override public void onFastForward() { stepSeekBy(prefs.getSeekSec() * 1000L); }
                @Override public void onRewind() { stepSeekBy(-prefs.getSeekSec() * 1000L); }
                @Override public void onSeekTo(long pos) { seekToPosition(pos); }
            });
            mediaSession.setActive(true);
        } catch (Exception ignored) {}
    }

    private void updateMediaSessionState(int state) {
        if (mediaSession == null) return;
        try {
            long pos = mMediaPlayer != null ? Math.max(0L, mMediaPlayer.getTime()) : 0L;
            PlaybackState ps = new PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                            | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                            | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND | PlaybackState.ACTION_SEEK_TO)
                    .setState(state, pos, currentSpeed)
                    .build();
            mediaSession.setPlaybackState(ps);
        } catch (Exception ignored) {}
    }

    private void updateMediaSessionMetadata(VideoItem item) {
        if (mediaSession == null || item == null) return;
        try {
            MediaMetadata md = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, item.title != null ? item.title : "Media")
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, item.folderName != null ? item.folderName : "SwiftPlayer")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, Math.max(totalLen, item.duration))
                    .build();
            mediaSession.setMetadata(md);
        } catch (Exception ignored) {}
    }

    private void registerNoisyReceiver() {
        if (noisyReceiverRegistered) return;
        try {
            IntentFilter f = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(noisyReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(noisyReceiver, f);
            }
            noisyReceiverRegistered = true;
        } catch (Exception ignored) {}
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
        playCurrentIndex();
    }

    private void handleLaunchIntent(Intent intent) {
        if (intent == null) return;
        launchedFromResume = intent.getBooleanExtra("from_resume", false);
        Uri data = intent.getData();
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && data != null) {
            VideoItem ext = new VideoItem();
            ext.title = resolveDisplayName(data);
            if ("content".equalsIgnoreCase(data.getScheme())) {
                File copied = copyUriToCache(data, "ext_media_" + System.currentTimeMillis() + "_" + ext.title);
                if (copied != null) {
                    if (tempIntentVideoFile != null && tempIntentVideoFile.exists()) tempIntentVideoFile.delete();
                    tempIntentVideoFile = copied;
                    ext.path = copied.getAbsolutePath();
                } else {
                    ext.path = data.toString();
                }
            } else if ("file".equalsIgnoreCase(data.getScheme()) && data.getPath() != null) {
                ext.path = data.getPath();
            } else {
                ext.path = data.toString();
            }
            PlaylistHolder.currentList = new ArrayList<>();
            PlaylistHolder.currentList.add(ext);
            PlaylistHolder.currentIndex = 0;
        } else if (PlaylistHolder.currentList.isEmpty() && intent.hasExtra("fallback_path")) {
            VideoItem fb = new VideoItem();
            fb.path = intent.getStringExtra("fallback_path");
            fb.title = intent.getStringExtra("fallback_title");
            PlaylistHolder.currentList.add(fb);
            PlaylistHolder.currentIndex = 0;
        }
    }

    private String resolveDisplayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.isEmpty()) return n;
            }
        } catch (Exception ignored) {}
        String last = uri.getLastPathSegment();
        return last != null && !last.isEmpty() ? last : "Media";
    }

    private File copyUriToCache(Uri uri, String fileName) {
        File out = new File(getCacheDir(), fileName.replaceAll("[^a-zA-Z0-9._-]", "_"));
        try (InputStream in = getContentResolver().openInputStream(uri); FileOutputStream fos = new FileOutputStream(out)) {
            if (in == null) return null;
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) fos.write(buf, 0, n);
            return out;
        } catch (Exception e) {
            out.delete();
            return null;
        }
    }

    private void updateBgPlayTint() {
        refreshQuickTools();
    }

    private void syncMuteUiOnly() {
        refreshQuickTools();
    }

    private int computeExtraRowFullWidth() {
        if (quickToolsExtraRow == null || quickToolsExtraRow.getChildCount() == 0) return 0;
        int total = 0;
        for (int i = 0; i < quickToolsExtraRow.getChildCount(); i++) {
            View child = quickToolsExtraRow.getChildAt(i);
            ViewGroup.LayoutParams lp = child.getLayoutParams();
            int cw = lp != null && lp.width > 0 ? lp.width : UiHelper.dp(this, 40);
            int marginEnd = (lp instanceof ViewGroup.MarginLayoutParams) ? ((ViewGroup.MarginLayoutParams) lp).getMarginEnd() : 0;
            total += cw + marginEnd;
        }
        return total;
    }

    private void applyQuickToolsSlideFraction(float frac) {
        quickToolsSlideFrac = Math.max(0f, Math.min(1f, frac));
        quickToolsExpanded = quickToolsSlideFrac >= 0.5f;
        if (quickToolsExtraRow != null) {
            if (quickToolsExtraFullW <= 0) {
                quickToolsExtraFullW = computeExtraRowFullWidth();
            }
            if (quickToolsExtraRow.getChildCount() == 0 || quickToolsSlideFrac <= 0.005f) {
                quickToolsExtraRow.setVisibility(View.GONE);
                quickToolsExtraRow.setAlpha(0f);
            } else {
                quickToolsExtraRow.setVisibility(View.VISIBLE);
                ViewGroup.LayoutParams lp = quickToolsExtraRow.getLayoutParams();
                if (lp != null) {
                    lp.width = Math.max(1, Math.round(quickToolsExtraFullW * quickToolsSlideFrac));
                    quickToolsExtraRow.setLayoutParams(lp);
                }
                quickToolsExtraRow.setAlpha(Math.min(1f, quickToolsSlideFrac * 1.15f));
            }
        }
        if (btnQuickToolsArrow != null) {
            btnQuickToolsArrow.setRotation(180f * quickToolsSlideFrac);
        }
    }

    private void animateQuickToolsTo(float targetFrac) {
        if (quickToolsAnim != null) {
            quickToolsAnim.cancel();
        }
        float clampedTarget = Math.max(0f, Math.min(1f, targetFrac));
        quickToolsAnim = android.animation.ValueAnimator.ofFloat(quickToolsSlideFrac, clampedTarget);
        quickToolsAnim.setDuration(190L);
        quickToolsAnim.setInterpolator(new android.view.animation.DecelerateInterpolator());
        quickToolsAnim.addUpdateListener(a -> applyQuickToolsSlideFraction((float) a.getAnimatedValue()));
        quickToolsAnim.start();
    }

    private void collapseQuickTools(boolean animate) {
        if (quickToolsScroll != null) {
            quickToolsScroll.scrollTo(0, 0);
        }
        if (quickToolsSlideFrac > 0.005f || quickToolsExpanded) {
            if (animate) {
                animateQuickToolsTo(0f);
            } else {
                if (quickToolsAnim != null) quickToolsAnim.cancel();
                applyQuickToolsSlideFraction(0f);
            }
        }
    }

    private void attachQuickToolsTouchTracker(View target, boolean isArrow) {
        if (target == null) return;
        final int touchSlop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        target.setOnTouchListener(new View.OnTouchListener() {
            float downRawX = 0f, downRawY = 0f, startFrac = 0f;
            boolean dragging = false;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (quickToolsExtraRow == null || quickToolsExtraRow.getChildCount() == 0) {
                    return false;
                }
                if (quickToolsExtraFullW <= 0) {
                    quickToolsExtraFullW = computeExtraRowFullWidth();
                }
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = e.getRawX();
                        downRawY = e.getRawY();
                        startFrac = quickToolsSlideFrac;
                        dragging = false;
                        handler.removeCallbacks(hideRun);
                        return isArrow || v == quickToolsContainer || v == quickToolsScroll;

                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downRawX;
                        float dy = e.getRawY() - downRawY;
                        if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) >= Math.abs(dy) * 0.7f) {
                            dragging = true;
                            if (quickToolsAnim != null) quickToolsAnim.cancel();
                            if (v.getParent() != null) {
                                v.getParent().requestDisallowInterceptTouchEvent(true);
                            }
                        }
                        if (dragging) {
                            float span = Math.max(UiHelper.dp(PlayerActivity.this, 110), quickToolsExtraFullW);
                            applyQuickToolsSlideFraction(startFrac + (dx / span));
                            return true;
                        }
                        return false;

                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (v.getParent() != null) {
                            v.getParent().requestDisallowInterceptTouchEvent(false);
                        }
                        if (dragging) {
                            dragging = false;
                            float dxEnd = e.getRawX() - downRawX;
                            float snapThreshold = dxEnd >= 0f ? 0.25f : 0.75f;
                            animateQuickToolsTo(quickToolsSlideFrac >= snapThreshold ? 1f : 0f);
                            scheduleHide();
                            return true;
                        }
                        if (e.getActionMasked() == MotionEvent.ACTION_UP && isArrow) {
                            animateQuickToolsTo(quickToolsSlideFrac >= 0.5f ? 0f : 1f);
                            scheduleHide();
                            return true;
                        }
                        scheduleHide();
                        return false;
                }
                return false;
            }
        });
    }

    private void refreshQuickTools() {
        if (quickToolsRow == null || quickToolsExtraRow == null) return;
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        PlayerOverlayHelper.populateQuickToolsBar(this, this, quickToolsRow, quickToolsExtraRow, landscape);
        quickToolsExtraFullW = computeExtraRowFullWidth();
        for (int i = 0; i < quickToolsRow.getChildCount(); i++) {
            attachQuickToolsTouchTracker(quickToolsRow.getChildAt(i), false);
        }
        for (int i = 0; i < quickToolsExtraRow.getChildCount(); i++) {
            attachQuickToolsTouchTracker(quickToolsExtraRow.getChildAt(i), false);
        }
        if (btnQuickToolsArrow != null) {
            btnQuickToolsArrow.setVisibility(quickToolsExtraRow.getChildCount() > 0 ? View.VISIBLE : View.GONE);
        }
        applyQuickToolsSlideFraction(quickToolsExpanded ? 1f : 0f);
    }

    private void updateDecoderButtonText() {
        if (btnDecoderMode == null) return;
        String[] labels = {"HW", "HW", "HW+", "SW"};
        int idx = Math.max(0, Math.min(3, activeDecoder > 0 ? activeDecoder : decoderMode));
        btnDecoderMode.setText(labels[idx]);
    }

    private int computeEqualizerHash(int preset, float preAmp, @Nullable float[] bands, int targetVol) {
        int h = 17;
        h = 31 * h + preset;
        h = 31 * h + Float.floatToIntBits(preAmp);
        h = 31 * h + targetVol;
        if (bands != null) {
            for (float b : bands) {
                h = 31 * h + Float.floatToIntBits(b);
            }
        }
        return h;
    }

    private void applyBoostedEqualizerForVolume(int targetVol) {
        if (mMediaPlayer == null) return;
        if (targetVol <= 100) {
            applySavedEqualizer();
            return;
        }
        int preset = prefs.getEqPresetIndex();
        eqPresetIndex = preset;
        int bandCount = Math.max(10, MediaPlayer.Equalizer.getBandCount());
        float[] customSaved = preset < 0 ? prefs.getEqBandAmps(bandCount) : null;
        float customPre = preset < 0 ? prefs.getEqPreAmp() : 0f;
        int hash = computeEqualizerHash(preset, customPre, customSaved, targetVol);
        if (hash == lastAppliedEqHash) return;

        float boostNorm = Math.max(0f, Math.min(1f, (targetVol - 100) / 100f));
        MediaPlayer.Equalizer eq = MediaPlayer.Equalizer.create();
        float basePre = 12f;
        float[] baseAmps = new float[bandCount];
        if (preset > 0 && preset <= MediaPlayer.Equalizer.getPresetCount()) {
            MediaPlayer.Equalizer peq = MediaPlayer.Equalizer.createFromPreset(preset - 1);
            basePre = peq.getPreAmp();
            for (int i = 0; i < bandCount; i++) baseAmps[i] = peq.getAmp(i);
        } else if (preset < 0 && customSaved != null) {
            basePre = customPre;
            System.arraycopy(customSaved, 0, baseAmps, 0, Math.min(bandCount, customSaved.length));
        }
        eq.setPreAmp(Math.min(20f, basePre + boostNorm * 8f));
        float extraBandGain = boostNorm * 4.5f;
        for (int i = 0; i < bandCount; i++) {
            eq.setAmp(i, Math.max(-20f, Math.min(20f, baseAmps[i] + extraBandGain)));
        }
        mMediaPlayer.setEqualizer(eq);
        lastAppliedEqHash = hash;
    }

    private PreloadedSubtitles preloadSubtitlesForPath(@Nullable String playPath) {
        if (prefs == null || !prefs.isSubAutoLoad() || playPath == null || playPath.startsWith("content://")) {
            return null;
        }
        try {
            ArrayList<File> subs = MediaProbeHelper.findMatchingSubtitles(playPath);
            if (subs.isEmpty()) return null;
            File primarySub = subs.get(0);
            List<SubtitleCueParser.Cue> parsed = SubtitleCueParser.parse(primarySub, prefs.getSubEncoding());
            return new PreloadedSubtitles(subs, primarySub, parsed);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void pausePlayback() {
        if (mMediaPlayer == null) return;
        isPausedByUser = true;
        isVolumeRamping = false;
        pendingPausedFrameRefresh = false;
        handler.removeCallbacks(pendingPausedFramePauseRun);
        ++pausePlaySeq;
        volumeRampHandler.removeCallbacksAndMessages(null);
        seekVolumeHandler.removeCallbacksAndMessages(null);
        seekAudioWaitingConverge = false;
        seekAudioToken++;
        if (btnPlayPause != null) btnPlayPause.setImageResource(R.drawable.ic_play);
        updateMediaSessionState(PlaybackState.STATE_PAUSED);
        handler.removeCallbacks(hideRun);
        try {
            if (mMediaPlayer.isPlaying()) {
                mMediaPlayer.pause();
            }
        } catch (Exception ignored) {}
    }

    private void resumePlayback() {
        if (mMediaPlayer == null) return;
        if (isEnded) {
            isEnded = false;
            playCurrentIndex();
            return;
        }
        isPausedByUser = false;
        pausedByTransientFocus = false;
        isVolumeRamping = false;
        pendingPausedFrameRefresh = false;
        handler.removeCallbacks(pendingPausedFramePauseRun);
        ++pausePlaySeq;
        ++seekAudioToken;
        volumeRampHandler.removeCallbacksAndMessages(null);
        seekVolumeHandler.removeCallbacksAndMessages(null);
        seekAudioWaitingConverge = false;
        volumeRampDone = true;
        if (!hasAudioFocus && prefs != null && prefs.isAudioFocus() && focusListener != null) {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                int afRes = am.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
                hasAudioFocus = (afRes == AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
            }
        }
        applyBoostedEqualizerForVolume(volumeBoost);
        try {
            mMediaPlayer.setVolume((isMuted || isDraggingSeek || isSwipeSeeking) ? 0 : volumeBoost);
        } catch (Exception ignored) {}
        try { mMediaPlayer.play(); } catch (Exception ignored) {}
        if (btnPlayPause != null) btnPlayPause.setImageResource(R.drawable.ic_pause);
        updateMediaSessionState(PlaybackState.STATE_PLAYING);
    }

    private void applyMuteState() {
        volumeRampHandler.removeCallbacksAndMessages(null);
        seekVolumeHandler.removeCallbacksAndMessages(null);
        isVolumeRamping = false;
        seekAudioToken++;
        if (mMediaPlayer != null) {
            if (!isMuted && !isPausedByUser) {
                applyBoostedEqualizerForVolume(volumeBoost);
            }
            mMediaPlayer.setVolume((isMuted || isPausedByUser) ? 0 : volumeBoost);
        }
        syncMuteUiOnly();
    }

    private void applyInitialLaunchOrientation(@Nullable Intent intent) {
        if (prefs == null) return;
        VideoItem item = null;
        if (PlaylistHolder.currentList != null && PlaylistHolder.currentIndex >= 0
                && PlaylistHolder.currentIndex < PlaylistHolder.currentList.size()) {
            item = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
        }
        if (item == null && intent != null) {
            int kw = intent.getIntExtra("known_width", 0);
            int kh = intent.getIntExtra("known_height", 0);
            if (kw > 0 && kh > 0) {
                VideoItem temp = new VideoItem();
                temp.width = kw;
                temp.height = kh;
                item = temp;
            }
        } else if (item != null && (item.width <= 0 || item.height <= 0) && intent != null) {
            int kw = intent.getIntExtra("known_width", 0);
            int kh = intent.getIntExtra("known_height", 0);
            if (kw > 0 && kh > 0) {
                item.width = kw;
                item.height = kh;
            }
        }
        applyResolvedOrientation(item);
    }

    private String resolveFolderName(VideoItem item) {
        if (item == null) return null;
        if (item.folderName != null && !item.folderName.isEmpty()) return item.folderName;
        if (item.path == null || item.path.startsWith("content://")) return null;
        File parent = new File(item.path).getParentFile();
        return parent != null ? parent.getName() : null;
    }

    private Boolean applyResolvedOrientation(VideoItem item) {
        int om = prefs.getOrientationMode();
        if (om == 1) {
            if (getRequestedOrientation() != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            }
            return Boolean.FALSE;
        }
        if (om == 2) {
            if (getRequestedOrientation() != ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
            }
            return Boolean.TRUE;
        }
        if (om == 3) {
            if (getRequestedOrientation() != ActivityInfo.SCREEN_ORIENTATION_SENSOR) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
            }
            return null;
        }
        if (item != null && item.width > 0 && item.height > 0) {
            boolean portrait = item.height > item.width;
            int targetOrient = portrait
                    ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
            if (getRequestedOrientation() != targetOrient) {
                setRequestedOrientation(targetOrient);
            }
            return portrait;
        }
        return null;
    }

    private void applyOrientationHudLayout() {
        boolean isPortrait = getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        if (tvTitle != null) {
            tvTitle.setSingleLine(isPortrait);
            tvTitle.setMaxLines(isPortrait ? 1 : 2);
        }
        if (btnTopAudio != null) btnTopAudio.setVisibility(isPortrait ? View.GONE : View.VISIBLE);
        if (btnTopSub != null) btnTopSub.setVisibility(isPortrait ? View.GONE : View.VISIBLE);
        if (quickToolsContainer != null) {
            quickToolsContainer.setVisibility(shortcutsEnabled ? View.VISIBLE : View.GONE);
        }
        applyTransportButtonSpacing(isPortrait);
        if (rightDrawerScroll != null && rightDrawerScroll.getLayoutParams() != null) {
            int screenW = getResources().getDisplayMetrics().widthPixels;
            int w = Math.min(UiHelper.dp(this, 410), Math.round(screenW * (isPortrait ? 0.85f : 0.50f)));
            if (rightDrawerScroll.getLayoutParams().width != w) {
                rightDrawerScroll.getLayoutParams().width = w;
                rightDrawerScroll.requestLayout();
            }
        }
        refreshQuickTools();
        updateDecoderButtonText();
    }

    private void applyTransportButtonSpacing(boolean isPortrait) {
        int edgeW = UiHelper.dp(this, isPortrait ? 42 : 48);
        int edgeH = UiHelper.dp(this, 48);
        int edgePad = UiHelper.dp(this, isPortrait ? 10 : 12);
        int transportW = UiHelper.dp(this, isPortrait ? 42 : 48);
        int transportPad = UiHelper.dp(this, isPortrait ? 9 : 11);
        int playSize = UiHelper.dp(this, isPortrait ? 50 : 54);
        int playPad = UiHelper.dp(this, isPortrait ? 8 : 9);
        int playGap = UiHelper.dp(this, isPortrait ? 6 : 18);
        int rightW = UiHelper.dp(this, isPortrait ? 38 : 48);
        int rightPad = UiHelper.dp(this, isPortrait ? 9 : 12);
        int rightGap = UiHelper.dp(this, isPortrait ? 6 : 8);

        if (btnLockScreen != null && btnLockScreen.getLayoutParams() != null) {
            ViewGroup.LayoutParams lp = btnLockScreen.getLayoutParams();
            lp.width = edgeW;
            lp.height = edgeH;
            btnLockScreen.setLayoutParams(lp);
            btnLockScreen.setPadding(edgePad, edgePad, edgePad, edgePad);
        }
        if (btnPrevVideo != null && btnPrevVideo.getLayoutParams() != null) {
            ViewGroup.LayoutParams lp = btnPrevVideo.getLayoutParams();
            lp.width = transportW;
            lp.height = edgeH;
            btnPrevVideo.setLayoutParams(lp);
            btnPrevVideo.setPadding(transportPad, transportPad, transportPad, transportPad);
        }
        if (btnPlayPause != null && btnPlayPause.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) btnPlayPause.getLayoutParams();
            lp.width = playSize;
            lp.height = playSize;
            lp.setMarginStart(playGap);
            lp.setMarginEnd(playGap);
            btnPlayPause.setLayoutParams(lp);
            btnPlayPause.setPadding(playPad, playPad, playPad, playPad);
        }
        if (btnNextVideo != null && btnNextVideo.getLayoutParams() != null) {
            ViewGroup.LayoutParams lp = btnNextVideo.getLayoutParams();
            lp.width = transportW;
            lp.height = edgeH;
            btnNextVideo.setLayoutParams(lp);
            btnNextVideo.setPadding(transportPad, transportPad, transportPad, transportPad);
        }
        if (btnFullscreen != null && btnFullscreen.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) btnFullscreen.getLayoutParams();
            lp.width = rightW;
            lp.height = edgeH;
            lp.setMarginEnd(rightGap);
            btnFullscreen.setLayoutParams(lp);
            btnFullscreen.setPadding(rightPad, rightPad, rightPad, rightPad);
        }
        if (btnPip != null && btnPip.getLayoutParams() != null) {
            ViewGroup.LayoutParams lp = btnPip.getLayoutParams();
            lp.width = rightW;
            lp.height = edgeH;
            btnPip.setLayoutParams(lp);
            btnPip.setPadding(rightPad, rightPad, rightPad, rightPad);
        }
    }

    private void applyResponsivePlayerPanelLayout() {
        updateStartOverPosition(false);
    }

    private void showStartOverPillIfNeeded() {
        handler.removeCallbacks(hideStartOverRun);
        if (btnStartOver == null) return;
        if (!startOverAvailable || isLocked || isModalOpen) {
            btnStartOver.animate().cancel();
            btnStartOver.setVisibility(View.GONE);
            btnStartOver.setTranslationY(0f);
            return;
        }
        btnStartOver.animate().cancel();
        btnStartOver.setTranslationY(0f);
        btnStartOver.setAlpha(0f);
        btnStartOver.setVisibility(View.VISIBLE);
        btnStartOver.bringToFront();
        btnStartOver.animate().alpha(1f).setDuration(180).start();
        updateStartOverPosition(false);
        handler.postDelayed(hideStartOverRun, 6000L);
    }

    private void hideStartOverPill(boolean animate) {
        handler.removeCallbacks(hideStartOverRun);
        if (btnStartOver == null || btnStartOver.getVisibility() != View.VISIBLE) return;
        btnStartOver.animate().cancel();
        if (animate) {
            btnStartOver.animate().alpha(0f).setDuration(180).withEndAction(() -> {
                if (btnStartOver != null) {
                    btnStartOver.setVisibility(View.GONE);
                    btnStartOver.setAlpha(1f);
                    btnStartOver.setTranslationY(0f);
                }
            }).start();
        } else {
            btnStartOver.setVisibility(View.GONE);
            btnStartOver.setAlpha(1f);
            btnStartOver.setTranslationY(0f);
        }
    }

    private void updateStartOverPosition(boolean animate) {
        if (btnStartOver == null || btnStartOver.getVisibility() != View.VISIBLE) return;
        if (controlsOverlay == null || controlsOverlay.getVisibility() != View.VISIBLE) {
            btnStartOver.animate().cancel();
            if (animate) btnStartOver.animate().translationY(0f).setDuration(180).start();
            else btnStartOver.setTranslationY(0f);
            return;
        }
        btnStartOver.post(() -> {
            if (isFinishing() || isDestroyed() || btnStartOver == null || btnStartOver.getVisibility() != View.VISIBLE) return;
            if (controlsOverlay == null || controlsOverlay.getVisibility() != View.VISIBLE) {
                btnStartOver.setTranslationY(0f);
                return;
            }
            int[] startLoc = new int[2];
            btnStartOver.getLocationInWindow(startLoc);
            float restingBottomY = (startLoc[1] - btnStartOver.getTranslationY()) + btnStartOver.getHeight();
            int gap = UiHelper.dp(this, 8);
            float targetBottomY = restingBottomY;
            if (seekBar != null && seekBar.getHeight() > 0) {
                int[] seekLoc = new int[2];
                seekBar.getLocationInWindow(seekLoc);
                targetBottomY = seekLoc[1] - gap;
            }
            float desiredTransY = Math.min(0f, targetBottomY - restingBottomY);
            btnStartOver.animate().cancel();
            if (animate) btnStartOver.animate().translationY(desiredTransY).setDuration(180).start();
            else btnStartOver.setTranslationY(desiredTransY);
        });
    }

    private void updateSubtitleHudClearance(boolean animate) {
        boolean hudShown = controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE;
        updateSubtitleHudClearanceForState(hudShown, animate);
    }

    private void updateSubtitleHudClearanceForState(boolean hudShown, boolean animate) {
        if (subtitleOverlay == null) return;
        if (hudShown && seekBar != null && subtitleOverlay.getParent() instanceof View) {
            View parent = (View) subtitleOverlay.getParent();
            int pw = parent.getWidth();
            int ph = parent.getHeight();
            if (seekBar.getHeight() > 0 && ph > 0 && seekBar.isLaidOut()) {
                int[] pLoc = new int[2];
                int[] sLoc = new int[2];
                parent.getLocationInWindow(pLoc);
                seekBar.getLocationInWindow(sLoc);
                int seekTop = sLoc[1] - pLoc[1];
                if (seekBarRow != null && seekBarRow.getHeight() > 0) {
                    int[] rLoc = new int[2];
                    seekBarRow.getLocationInWindow(rLoc);
                    seekTop = Math.min(seekTop, rLoc[1] - pLoc[1]);
                }
                subtitleOverlay.updateHudClearance(seekTop, true, animate);
            } else {
                if (pw > 0 && ph > 0 && bottomControls != null) {
                    bottomControls.measure(
                            View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.AT_MOST)
                    );
                    int measuredBottomH = bottomControls.getMeasuredHeight();
                    int rowOffsetY = seekBarRow != null ? Math.round(seekBarRow.getTranslationY()) : 0;
                    int predictedSeekTop = Math.max(0, ph - measuredBottomH + bottomControls.getPaddingTop() + rowOffsetY);
                    subtitleOverlay.updateHudClearance(predictedSeekTop, true, animate);
                }
                seekBar.post(() -> {
                    if (isFinishing() || isDestroyed() || subtitleOverlay == null) return;
                    boolean stillShown = controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE;
                    if (!stillShown) {
                        subtitleOverlay.updateHudClearance(-1, false, animate);
                        return;
                    }
                    View p = (View) subtitleOverlay.getParent();
                    if (p != null && seekBar.getHeight() > 0) {
                        int[] pLoc = new int[2];
                        int[] sLoc = new int[2];
                        p.getLocationInWindow(pLoc);
                        seekBar.getLocationInWindow(sLoc);
                        int seekTop = sLoc[1] - pLoc[1];
                        if (seekBarRow != null && seekBarRow.getHeight() > 0) {
                            int[] rLoc = new int[2];
                            seekBarRow.getLocationInWindow(rLoc);
                            seekTop = Math.min(seekTop, rLoc[1] - pLoc[1]);
                        }
                        subtitleOverlay.updateHudClearance(seekTop, true, false);
                    }
                });
            }
        } else {
            subtitleOverlay.updateHudClearance(-1, false, animate);
        }
    }

    private void hideControlsImmediately() {
        handler.removeCallbacks(hideRun);
        if (controlsOverlay != null) {
            controlsOverlay.animate().cancel();
            controlsOverlay.setAlpha(1f);
            controlsOverlay.setVisibility(View.GONE);
        }
        collapseQuickTools(false);
        updateStartOverPosition(false);
        updateSubtitleHudClearanceForState(false, true);
        hideSystemUI();
    }

    private void hideControlsOnTap() {
        handler.removeCallbacks(hideRun);
        collapseQuickTools(true);
        if (controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE) {
            controlsOverlay.animate().cancel();
            controlsOverlay.animate()
                    .alpha(0f)
                    .setDuration(130L)
                    .withEndAction(() -> {
                        if (!isFinishing() && !isDestroyed() && controlsOverlay != null) {
                            controlsOverlay.setVisibility(View.GONE);
                            controlsOverlay.setAlpha(1f);
                        }
                    })
                    .start();
        }
        updateStartOverPosition(false);
        updateSubtitleHudClearanceForState(false, true);
        hideSystemUI();
    }

    private void hideSystemUI() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    private void showSystemBars() {
        boolean showClock = prefs == null || prefs.isShowPlayerClock();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                if (showClock) c.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                else {
                    c.hide(WindowInsets.Type.statusBars());
                    c.show(WindowInsets.Type.navigationBars());
                }
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
            if (!showClock) flags |= View.SYSTEM_UI_FLAG_FULLSCREEN;
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    @Override
    public int beginModal() {
        handler.removeCallbacks(hideRun);
        handler.removeCallbacks(hideHudRun);
        isModalOpen = true;
        if (controlsOverlay != null) controlsOverlay.setVisibility(View.GONE);
        hideStartOverPill(false);
        if (topHudPill != null) topHudPill.setVisibility(View.GONE);
        if (seekHudContainer != null) seekHudContainer.setVisibility(View.GONE);
        if (tvGestureHud != null) tvGestureHud.setVisibility(View.GONE);
        if (tvLeftSeekHud != null) tvLeftSeekHud.setVisibility(View.GONE);
        if (tvRightSeekHud != null) tvRightSeekHud.setVisibility(View.GONE);
        hideSystemUI();
        return ++modalToken;
    }

    @Override
    public void endModal(int token) {
        if (token != modalToken) return;
        isModalOpen = false;
        if (isFinishing() || isDestroyed()) return;
        if (mMediaPlayer != null && !mMediaPlayer.isPlaying() && !isLocked) {
            showControls();
        } else {
            if (controlsOverlay != null) controlsOverlay.setVisibility(View.GONE);
            hideSystemUI();
        }
    }

    private void playCurrentIndex() {
        if (PlaylistHolder.currentList == null || PlaylistHolder.currentList.isEmpty()) { finish(); return; }
        if (PlaylistHolder.currentIndex < 0) PlaylistHolder.currentIndex = 0;
        if (PlaylistHolder.currentIndex >= PlaylistHolder.currentList.size()) PlaylistHolder.currentIndex = 0;

        final int seq = ++playbackSeq;
        pendingPlayStartRun = null;
        handler.removeCallbacks(seekFlushRun);
        handler.removeCallbacks(hwFallbackWatchdogRun);
        handler.removeCallbacks(pendingPausedFramePauseRun);
        volumeRampHandler.removeCallbacksAndMessages(null);
        seekVolumeHandler.removeCallbacksAndMessages(null);
        seekCoordinator.reset();

        volumeBoost = prefs != null ? prefs.getDefaultVolumeBoost() : 100;
        isEnded = false;
        pausedByTransientFocus = false;
        voutReceived = false;
        fallbackAttempted = false;
        autoLangApplied = false;
        currentProbe = null;
        lastPreloadedSubs = null;
        activeExternalCues = null;
        externalSubtitleName = null;
        usingExternalSubtitle = false;
        if (subtitleOverlay != null) subtitleOverlay.setSubtitleText("");

        // Stop any previous item synchronously before probing/scanning so audio never overlaps on Next/Prev
        if (hasStartedPlayback && mMediaPlayer != null) {
            try { mMediaPlayer.setVolume(0); } catch (Exception ignored) {}
            try { mMediaPlayer.stop(); } catch (Exception ignored) {}
        }

        videoRotationDeg = 0;
        isMirrored = false;
        zoomScale = 1.0f;
        applyVideoTransform();

        VideoItem item = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
        PlaylistHolder.lastPlayedPath = item.path;
        tvTitle.setText(item.title != null ? item.title : "Media");
        dblTapExpireAt = 0;
        seekHudContainer.setVisibility(View.GONE);
        seekBar.setProgress(0);
        seekBar.setMax((int) Math.max(1000L, item.duration));
        totalLen = Math.max(0L, item.duration);
        tvCurrentTime.setText("00:00");
        tvRemainingTime.setText(formatEndTime(0, totalLen));
        if (tvAbBadge != null) tvAbBadge.setVisibility(View.GONE);
        cleanupVaultPlay();

        if (!item.isVaultItem && item.path != null) {
            prefs.addHistory(item.path, item.title);
            String folderKey = resolveFolderName(item);
            if (folderKey != null) prefs.setFolderLastVideo(folderKey, item.path);
            prefs.markWatched(item.path);
        }

        if (item.isVaultItem) {
            LinearLayout waitBox = new LinearLayout(this);
            waitBox.setOrientation(LinearLayout.HORIZONTAL);
            waitBox.setGravity(Gravity.CENTER_VERTICAL);
            int pad = UiHelper.dp(this, 20);
            waitBox.setPadding(pad, pad, pad, pad);
            ProgressBar pb = new ProgressBar(this);
            waitBox.addView(pb, new LinearLayout.LayoutParams(UiHelper.dp(this, 28), UiHelper.dp(this, 28)));
            TextView msg = new TextView(this);
            msg.setText("Preparing private video...");
            msg.setTextColor(0xFFF2F3F5);
            msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            msg.setPadding(UiHelper.dp(this, 16), 0, 0, 0);
            waitBox.addView(msg);
            AlertDialog waitDlg = UiHelper.showDialog(
                    UiHelper.dialogBuilder(this).setTitle("Opening Vault Item").setView(waitBox).setCancelable(false));
            playerBgExec.execute(() -> {
                File f = vaultManager.getPlayableFile(item);
                MediaProbeHelper.ProbeInfo probe = (f != null && f.exists())
                        ? MediaProbeHelper.probeMedia(this, f.getAbsolutePath()) : null;
                applyProbeToItem(item, probe);
                PreloadedSubtitles preSubs = (f != null && f.exists())
                        ? preloadSubtitlesForPath(f.getAbsolutePath()) : null;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || seq != playbackSeq) {
                        if (waitDlg.isShowing()) waitDlg.dismiss();
                        return;
                    }
                    if (waitDlg.isShowing()) waitDlg.dismiss();
                    if (f != null && f.exists()) {
                        activeVaultItem = item;
                        if (f.getAbsolutePath().contains("/cache/")) tempVaultFile = f;
                        currentProbe = probe;
                        lastPreloadedSubs = preSubs;
                        Boolean desiredPortrait = applyResolvedOrientation(item);
                        startMediaInternal(f.getAbsolutePath(), item.path, item, probe, seq, desiredPortrait, null, preSubs, null);
                    } else {
                        Toast.makeText(this, "Decryption failed", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
            });
        } else if (item.path != null) {
            playerBgExec.execute(() -> {
                MediaProbeHelper.ProbeInfo probe = MediaProbeHelper.probeMedia(this, item.path);
                applyProbeToItem(item, probe);
                PreloadedSubtitles preSubs = preloadSubtitlesForPath(item.path);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || seq != playbackSeq) return;
                    currentProbe = probe;
                    lastPreloadedSubs = preSubs;
                    if (item.duration > 0L) {
                        totalLen = item.duration;
                        seekBar.setMax((int) Math.max(1000L, item.duration));
                        tvRemainingTime.setText(formatEndTime(0, totalLen));
                    }
                    updateMediaSessionMetadata(item);
                    Boolean desiredPortrait = applyResolvedOrientation(item);
                    startMediaInternal(item.path, item.path, item, probe, seq, desiredPortrait, null, preSubs, null);
                });
            });
        } else {
            finish();
        }
    }

    private static void applyProbeToItem(VideoItem item, @Nullable MediaProbeHelper.ProbeInfo probe) {
        if (item == null || probe == null) return;
        if (probe.width > 0 && probe.height > 0) {
            item.width = probe.width;
            item.height = probe.height;
        }
        if (probe.durationMs > 0L && item.duration <= 0L) item.duration = probe.durationMs;
        if (!probe.videoCodec.isEmpty()) item.videoCodec = probe.videoCodec;
        if (!probe.audioCodec.isEmpty()) item.audioCodec = probe.audioCodec;
        if (probe.frameRate > 0f) item.frameRate = probe.frameRate;
        if (probe.bitrate > 0) item.bitrate = probe.bitrate;
        if (probe.audioChannels > 0) item.audioChannels = probe.audioChannels;
        if (probe.audioSampleRate > 0) item.audioSampleRate = probe.audioSampleRate;
        item.orientationVerified = true;
    }

    private void schedulePlayWhenSurfaceReady(final int seq, final Boolean desiredPortrait) {
        final long startedWaitingAt = SystemClock.elapsedRealtime();
        final boolean[] started = {false};
        pendingPlayStartRun = new Runnable() {
            @Override public void run() {
                if (started[0] || isFinishing() || isDestroyed() || mMediaPlayer == null || seq != playbackSeq) {
                    return;
                }
                boolean attached = mMediaPlayer.getVLCVout().areViewsAttached();
                int lw = mVideoLayout != null ? mVideoLayout.getWidth() : 0;
                int lh = mVideoLayout != null ? mVideoLayout.getHeight() : 0;
                boolean hasSurface = surfacesCreated;
                long waited = SystemClock.elapsedRealtime() - startedWaitingAt;
                boolean orientationMatches = desiredPortrait == null
                        || (desiredPortrait ? lh >= lw : lw >= lh)
                        || waited >= 260L;
                if ((attached && hasSurface && lw > 0 && lh > 0 && orientationMatches) || waited >= 450L) {
                    started[0] = true;
                    if (pendingPlayStartRun == this) pendingPlayStartRun = null;
                    if (!attached && mVideoLayout != null) {
                        mMediaPlayer.attachViews(mVideoLayout, null, true, false);
                    }
                    if (lw > 0 && lh > 0) {
                        mMediaPlayer.getVLCVout().setWindowSize(lw, lh);
                    }
                    mMediaPlayer.updateVideoSurfaces();
                    if (isMuted || pendingPausedFrameRefresh || (resumeSeekPending && !usedStartTimeOption)) {
                        try { mMediaPlayer.setVolume(0); } catch (Exception ignored) {}
                    } else {
                        applyBoostedEqualizerForVolume(volumeBoost);
                        try { mMediaPlayer.setVolume(volumeBoost); } catch (Exception ignored) {}
                    }
                    mMediaPlayer.play();
                    if (activeDecoder != MediaProbeHelper.DECODER_SW && !fallbackAttempted && prefs.isAutoHwToSwFallback()) {
                        handler.removeCallbacks(hwFallbackWatchdogRun);
                        handler.postDelayed(hwFallbackWatchdogRun, 1350L);
                    }
                } else {
                    handler.postDelayed(this, 16L);
                }
            }
        };
        if (mVideoLayout != null) {
            mVideoLayout.post(pendingPlayStartRun);
        } else {
            pendingPlayStartRun.run();
        }
    }

    private void checkHwFallbackWatchdog() {
        if (isFinishing() || isDestroyed() || mMediaPlayer == null) return;
        if (voutReceived || fallbackAttempted || activeDecoder == MediaProbeHelper.DECODER_SW) return;
        if (PlaylistHolder.currentList == null || PlaylistHolder.currentIndex < 0 || PlaylistHolder.currentIndex >= PlaylistHolder.currentList.size()) return;
        VideoItem cur = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
        triggerHwToSwFallback(cur);
    }

    private RestoreContext captureCurrentRestoreContext(long posMs, boolean autoPlay, int forcedDecoder) {
        return new RestoreContext(
                posMs, autoPlay, ratioMode, zoomScale, videoRotationDeg, isMirrored,
                audioDelayMs, subDelayMs, startOverAvailable, forcedDecoder,
                activeExternalCues, externalSubtitleName, usingExternalSubtitle, lastPreloadedSubs);
    }

    private void triggerHwToSwFallback(VideoItem item) {
        if (fallbackAttempted || mMediaPlayer == null) return;
        fallbackAttempted = true;
        long pos = seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime());
        String playPath = (item.isVaultItem && tempVaultFile != null) ? tempVaultFile.getAbsolutePath() : item.path;
        Boolean desiredPortrait = applyResolvedOrientation(item);
        RestoreContext ctx = captureCurrentRestoreContext(pos, !isPausedByUser, MediaProbeHelper.DECODER_SW);
        startMediaInternal(playPath, item.path, item, currentProbe, ++playbackSeq, desiredPortrait, MediaProbeHelper.DECODER_SW, lastPreloadedSubs, ctx);
        showHud("Switched to Software Decoder");
    }

    private void startMedia(
            String playPath,
            String keyPath,
            VideoItem item,
            @Nullable MediaProbeHelper.ProbeInfo probe,
            int seq,
            Boolean desiredPortrait,
            @Nullable Integer forcedDecoderOverride) {
        startMediaInternal(playPath, keyPath, item, probe, seq, desiredPortrait, forcedDecoderOverride, lastPreloadedSubs, null);
    }

    private void startMediaInternal(
            String playPath,
            String keyPath,
            VideoItem item,
            @Nullable MediaProbeHelper.ProbeInfo probe,
            int seq,
            Boolean desiredPortrait,
            @Nullable Integer forcedDecoderOverride,
            @Nullable PreloadedSubtitles preSubs,
            @Nullable RestoreContext restoreCtx) {
        if (mLibVLC == null || mMediaPlayer == null) return;
        try {
            volumeRampHandler.removeCallbacksAndMessages(null);
            seekVolumeHandler.removeCallbacksAndMessages(null);
            handler.removeCallbacks(pendingPausedFramePauseRun);
            seekAudioToken++;
            pausePlaySeq++;
            isEnded = false;
            isVolumeRamping = false;
            usedStartTimeOption = false;
            leftToBackground = false;
            resumeAfterBackground = false;
            lastAppliedEqHash = Integer.MIN_VALUE;
            handler.removeCallbacks(seekFlushRun);
            handler.removeCallbacks(hwFallbackWatchdogRun);
            seekCoordinator.reset();
            seekAudioWaitingConverge = false;
            mediaPlayingEventReceived = false;
            resumeSeekPending = false;
            voutReceived = false;
            autoLangApplied = false;

            if (restoreCtx != null) {
                isPausedByUser = !restoreCtx.autoPlay;
                pendingPausedFrameRefresh = !restoreCtx.autoPlay;
                ratioMode = restoreCtx.ratioMode;
                zoomScale = restoreCtx.zoomScale;
                videoRotationDeg = restoreCtx.rotationDeg;
                isMirrored = restoreCtx.mirrored;
                audioDelayMs = restoreCtx.audioDelayMs;
                subDelayMs = restoreCtx.subDelayMs;
                startOverAvailable = restoreCtx.startOverAvailable;
                activeExternalCues = restoreCtx.externalCues;
                externalSubtitleName = restoreCtx.externalSubtitleName;
                usingExternalSubtitle = restoreCtx.usingExternalSubtitle;
                if (preSubs == null) preSubs = restoreCtx.preloadedSubs;
            } else {
                isPausedByUser = false;
                pendingPausedFrameRefresh = false;
                activeExternalCues = null;
                externalSubtitleName = null;
                usingExternalSubtitle = false;
                collapseQuickTools(false);
                if (subtitleOverlay != null) subtitleOverlay.setSubtitleText("");
            }

            if (hasStartedPlayback) {
                try { mMediaPlayer.setVolume(0); } catch (Exception ignored) {}
                try { mMediaPlayer.stop(); } catch (Exception ignored) {}
            }
            hasStartedPlayback = true;

            if (mCurrentMedia != null) {
                try { mCurrentMedia.release(); } catch (Exception ignored) {}
                mCurrentMedia = null;
            }

            if (!mMediaPlayer.getVLCVout().areViewsAttached() && mVideoLayout != null) {
                mMediaPlayer.attachViews(mVideoLayout, null, true, false);
            }

            Media media = playPath.startsWith("content://")
                    ? new Media(mLibVLC, Uri.parse(playPath))
                    : new Media(mLibVLC, playPath);
            media.addOption(":file-caching=500");
            media.addOption(":network-caching=800");
            media.addOption(":input-fast-seek");

            if (prefs.isPitchPreserveSpeed() && Math.abs(currentSpeed - 1.0f) >= 0.01f) {
                media.addOption(":audio-time-stretch");
            } else {
                media.addOption(":no-audio-time-stretch");
            }

            long itemDuration = item != null ? item.duration : (probe != null ? probe.durationMs : 0L);
            int fileOverride = keyPath != null ? prefs.getFileDecoderMode(keyPath) : -1;
            int userMode = fileOverride >= 0 ? fileOverride : decoderMode;
            if (forcedDecoderOverride != null) {
                activeDecoder = forcedDecoderOverride;
            } else if (restoreCtx != null && restoreCtx.forcedDecoder > 0) {
                activeDecoder = restoreCtx.forcedDecoder;
            } else {
                activeDecoder = MediaProbeHelper.resolveAutoDecoderDecision(userMode, probe, itemDuration, prefs.hasActiveVideoFilters());
            }

            boolean isShortClip = itemDuration > 0L && itemDuration <= 20_000L;
            if (activeDecoder == MediaProbeHelper.DECODER_SW) {
                media.setHWDecoderEnabled(false, false);
                media.addOption(":avcodec-threads=4");
                if (isShortClip) {
                    media.addOption(":no-drop-late-frames");
                    media.addOption(":no-skip-frames");
                } else {
                    media.addOption(":drop-late-frames");
                    media.addOption(":skip-frames");
                }
            } else if (activeDecoder == MediaProbeHelper.DECODER_HW_PLUS) {
                media.setHWDecoderEnabled(true, true);
                media.addOption(":no-drop-late-frames");
                media.addOption(":no-skip-frames");
            } else {
                media.setHWDecoderEnabled(true, false);
                media.addOption(":no-drop-late-frames");
                media.addOption(":no-skip-frames");
                if (isShortClip) {
                    media.addOption(":no-mediacodec-dr");
                    media.addOption(":no-omxil-dr");
                }
            }

            if (restoreCtx != null) {
                pendingResumeApplied = false;
                pendingResumeMs = Math.max(0L, restoreCtx.posMs);
                resumeSeekPending = pendingResumeMs > 0L && (itemDuration <= 0L || pendingResumeMs < itemDuration - 1000L);
            } else {
                long rawSaved = (prefs.isResumeEnabled() && keyPath != null) ? prefs.getPosition(keyPath) : 0L;
                pendingResumeApplied = false;
                pendingResumeMs = PrefsManager.computeResumeBackstepMs(rawSaved, itemDuration);
                resumeSeekPending = pendingResumeMs > 0L && (itemDuration <= 0L || pendingResumeMs < itemDuration - 1500L);
                startOverAvailable = resumeSeekPending;
            }

            if (resumeSeekPending && pendingResumeMs >= 2000L && playPath != null && !playPath.startsWith("content://")) {
                media.addOption(":start-time=" + String.format(Locale.US, "%.3f", pendingResumeMs / 1000.0));
                usedStartTimeOption = true;
            }

            mCurrentMedia = media;
            mMediaPlayer.setMedia(media);

            // Attach preloaded external subtitles BEFORE play() so LibVLC doesn't hitch mid-stream
            if (preSubs != null && preSubs.files != null && !preSubs.files.isEmpty()) {
                boolean hasParsedPrimary = preSubs.primaryCues != null && !preSubs.primaryCues.isEmpty();
                if (restoreCtx == null && hasParsedPrimary && preSubs.primaryFile != null) {
                    activeExternalCues = preSubs.primaryCues;
                    externalSubtitleName = preSubs.primaryFile.getName();
                    usingExternalSubtitle = true;
                }
                int startIdx = hasParsedPrimary ? 1 : 0;
                for (int i = startIdx; i < preSubs.files.size(); i++) {
                    mMediaPlayer.addSlave(Media.Slave.Type.Subtitle, Uri.fromFile(preSubs.files.get(i)), i == 0);
                }
            }

            // Only hold initial volume at 0 if we still need a post-start manual seek or a silent paused-frame render
            volumeRampDone = !(resumeSeekPending && !usedStartTimeOption) && !pendingPausedFrameRefresh;

            attachPlayerListener(seq);
            applyRatioMode();
            applyVideoTransform();
            if (Math.abs(currentSpeed - 1.0f) >= 0.01f) {
                mMediaPlayer.setRate(currentSpeed);
            }
            if (audioDelayMs != 0L) {
                try { mMediaPlayer.setAudioDelay(audioDelayMs * 1000L); } catch (Exception ignored) {}
            }
            if (subDelayMs != 0L) {
                try { mMediaPlayer.setSpuDelay(subDelayMs * 1000L); } catch (Exception ignored) {}
            }
            if (pendingPausedFrameRefresh || !volumeRampDone || isMuted) {
                applySavedEqualizer();
                try { mMediaPlayer.setVolume(0); } catch (Exception ignored) {}
            } else {
                applyBoostedEqualizerForVolume(volumeBoost);
                try { mMediaPlayer.setVolume(volumeBoost); } catch (Exception ignored) {}
            }
            syncMuteUiOnly();
            updateDecoderButtonText();
            if (resumeSeekPending && pendingResumeMs > 0L) {
                updateSeekUi(pendingResumeMs, Math.max(totalLen, itemDuration));
            }
            if (pendingPausedFrameRefresh) {
                if (btnPlayPause != null) btnPlayPause.setImageResource(R.drawable.ic_play);
                updateMediaSessionState(PlaybackState.STATE_PAUSED);
                pendingPausedFramePauseRun = () -> {
                    if (isFinishing() || isDestroyed() || mMediaPlayer == null || seq != playbackSeq) return;
                    if (pendingPausedFrameRefresh) {
                        pendingPausedFrameRefresh = false;
                        try { mMediaPlayer.pause(); } catch (Exception ignored) {}
                        isPausedByUser = true;
                        try { mMediaPlayer.setVolume(isMuted ? 0 : volumeBoost); } catch (Exception ignored) {}
                        if (btnPlayPause != null) btnPlayPause.setImageResource(R.drawable.ic_play);
                        updateMediaSessionState(PlaybackState.STATE_PAUSED);
                    }
                };
                handler.postDelayed(pendingPausedFramePauseRun, 800L);
            }
            schedulePlayWhenSurfaceReady(seq, desiredPortrait);

            if (restoreCtx == null) {
                if (!isModalOpen) {
                    hideControlsImmediately();
                }
                showStartOverPillIfNeeded();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Cannot open media", Toast.LENGTH_SHORT).show();
        }
    }

    private void applySavedEqualizer() {
        if (mMediaPlayer == null) return;
        int preset = prefs.getEqPresetIndex();
        eqPresetIndex = preset;
        if (preset == 0) {
            int hash = computeEqualizerHash(0, 0f, null, 100);
            if (hash == lastAppliedEqHash) return;
            mMediaPlayer.setEqualizer(null);
            lastAppliedEqHash = hash;
        } else if (preset > 0 && preset <= MediaPlayer.Equalizer.getPresetCount()) {
            int hash = computeEqualizerHash(preset, 0f, null, 100);
            if (hash == lastAppliedEqHash) return;
            mMediaPlayer.setEqualizer(MediaPlayer.Equalizer.createFromPreset(preset - 1));
            lastAppliedEqHash = hash;
        } else {
            int bandCount = Math.max(10, MediaPlayer.Equalizer.getBandCount());
            float[] amps = prefs.getEqBandAmps(bandCount);
            float pre = prefs.getEqPreAmp();
            int hash = computeEqualizerHash(preset, pre, amps, 100);
            if (hash == lastAppliedEqHash) return;
            MediaPlayer.Equalizer eq = MediaPlayer.Equalizer.create();
            eq.setPreAmp(pre);
            for (int i = 0; i < bandCount; i++) eq.setAmp(i, amps[i]);
            mMediaPlayer.setEqualizer(eq);
            lastAppliedEqHash = hash;
        }
    }

    private void applyPreferredLanguageTracks() {
        if (autoLangApplied || mMediaPlayer == null) return;
        autoLangApplied = true;
        String alang = prefs.getPreferredAudioLang().trim().toLowerCase(Locale.US);
        if (!alang.isEmpty()) {
            int curAudioId = mMediaPlayer.getAudioTrack();
            MediaPlayer.TrackDescription[] tracks = mMediaPlayer.getAudioTracks();
            if (tracks != null) {
                for (MediaPlayer.TrackDescription td : tracks) {
                    if (td.id >= 0 && td.name != null && td.name.toLowerCase(Locale.US).contains(alang)) {
                        if (curAudioId != td.id) {
                            mMediaPlayer.setAudioTrack(td.id);
                        }
                        break;
                    }
                }
            }
        }
        if (usingExternalSubtitle) {
            try { mMediaPlayer.setSpuTrack(-1); } catch (Exception ignored) {}
            return;
        }
        String slang = prefs.getPreferredSubLang().trim().toLowerCase(Locale.US);
        if (!slang.isEmpty()) {
            int curSpuId = mMediaPlayer.getSpuTrack();
            MediaPlayer.TrackDescription[] tracks = mMediaPlayer.getSpuTracks();
            if (tracks != null) {
                for (MediaPlayer.TrackDescription td : tracks) {
                    if (td.id >= 0 && td.name != null && td.name.toLowerCase(Locale.US).contains(slang)) {
                        if (curSpuId != td.id) {
                            mMediaPlayer.setSpuTrack(td.id);
                        }
                        break;
                    }
                }
            }
        }
    }

    private String formatEndTime(long posMs, long totalMs) {
        if (prefs != null && !prefs.isShowRemainingTime()) {
            return fmt(Math.max(0, totalMs));
        }
        return "-" + fmt(Math.max(0, totalMs - posMs));
    }

    private void updateSeekUi(long targetMs, long lengthMs) {
        if (!isDraggingSeek) seekBar.setProgress((int) targetMs);
        tvCurrentTime.setText(fmt(targetMs));
        tvRemainingTime.setText(formatEndTime(targetMs, lengthMs));
    }

    private void restoreAudioAfterSeek(final int seq, final int token, long delayMs) {
        seekVolumeHandler.removeCallbacksAndMessages(null);
        if (mMediaPlayer == null || isMuted || isDraggingSeek || isSwipeSeeking || pendingPausedFrameRefresh) {
            return;
        }
        final int target = volumeBoost;
        applyBoostedEqualizerForVolume(target);
        if (delayMs <= 0L) {
            try { mMediaPlayer.setVolume(target); } catch (Exception ignored) {}
            return;
        }
        seekVolumeHandler.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed() && mMediaPlayer != null && seq == playbackSeq
                    && token == seekAudioToken && !isMuted && !isDraggingSeek && !isSwipeSeeking && !pendingPausedFrameRefresh) {
                try { mMediaPlayer.setVolume(target); } catch (Exception ignored) {}
            }
        }, delayMs);
    }

    private void dispatchSeekDirect(long targetMs, boolean fastSeek, boolean fromRelease) {
        if (mMediaPlayer == null) return;
        final int seq = playbackSeq;
        final int token = ++seekAudioToken;
        volumeRampHandler.removeCallbacksAndMessages(null);
        seekVolumeHandler.removeCallbacksAndMessages(null);
        isVolumeRamping = false;
        seekAudioWaitingConverge = false;
        isEnded = false;

        final boolean holdingDragMute = isDraggingSeek || isSwipeSeeking;
        if (holdingDragMute || isMuted) {
            try { mMediaPlayer.setVolume(0); } catch (Exception ignored) {}
        }

        try {
            mMediaPlayer.setTime(targetMs, fastSeek);
        } catch (Exception ignored) {}

        if (!holdingDragMute && !isMuted && !pendingPausedFrameRefresh) {
            volumeRampDone = true;
            if (fromRelease) {
                restoreAudioAfterSeek(seq, token, 35L);
            } else {
                int curVol = 0;
                try { curVol = mMediaPlayer.getVolume(); } catch (Exception ignored) {}
                if (curVol != volumeBoost) {
                    applyBoostedEqualizerForVolume(volumeBoost);
                    try { mMediaPlayer.setVolume(volumeBoost); } catch (Exception ignored) {}
                }
            }
        }
    }

    private void requestSeek(long positionMs, boolean updateUi, boolean fastSeek, boolean fromRelease) {
        if (mMediaPlayer == null) return;
        long length = Math.max(totalLen, mMediaPlayer.getLength());
        long now = SystemClock.elapsedRealtime();
        SeekCoordinator.SeekAction action = seekCoordinator.requestSeek(positionMs, length, now, fromRelease);
        if (updateUi) {
            updateSeekUi(action.targetMs, length);
        }
        if (action.dispatchNow) {
            handler.removeCallbacks(seekFlushRun);
            dispatchSeekDirect(action.targetMs, fastSeek, fromRelease);
        } else if (action.scheduleFlushDelayMs > 0L) {
            handler.removeCallbacks(seekFlushRun);
            handler.postDelayed(seekFlushRun, action.scheduleFlushDelayMs);
        } else if (fromRelease && !isMuted && !isDraggingSeek && !isSwipeSeeking) {
            restoreAudioAfterSeek(playbackSeq, ++seekAudioToken, 20L);
        }
    }

    private void flushPendingSeek() {
        if (isFinishing() || isDestroyed() || mMediaPlayer == null) return;
        SeekCoordinator.SeekAction action = seekCoordinator.popPendingFlush(SystemClock.elapsedRealtime());
        if (action.dispatchNow && action.targetMs >= 0L) {
            long length = Math.max(totalLen, mMediaPlayer.getLength());
            updateSeekUi(action.targetMs, length);
            dispatchSeekDirect(action.targetMs, true, !(isDraggingSeek || isSwipeSeeking));
        }
    }

    private void seekToPosition(long positionMs) {
        requestSeek(positionMs, true, true, false);
    }

    private void stepSeekBy(long deltaMs) {
        if (mMediaPlayer == null) return;
        long max = Math.max(totalLen, mMediaPlayer.getLength());
        long cur = seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime());
        long t = max > 0 ? Math.max(0L, Math.min(max, cur + deltaMs)) : Math.max(0L, cur + deltaMs);
        seekToPosition(t);
        showSeekHud(t, deltaMs);
    }

    private void attachPlayerListener(final int seq) {
        if (mMediaPlayer == null) return;
        mMediaPlayer.setEventListener(ev -> {
            // Only enforce 0 volume on LibVLC thread when intentionally muted, paused-frame rendering, dragging, or waiting for initial seek
            if (seq == playbackSeq && (pendingPausedFrameRefresh || isMuted || isDraggingSeek || isSwipeSeeking || !volumeRampDone)) {
                if (ev.type == MediaPlayer.Event.Opening
                        || ev.type == MediaPlayer.Event.ESAdded
                        || ev.type == MediaPlayer.Event.Buffering
                        || ev.type == MediaPlayer.Event.Playing) {
                    try { mMediaPlayer.setVolume(0); } catch (Exception ignored) {}
                }
            }
            runOnUiThread(() -> {
            if (isFinishing() || isDestroyed() || mMediaPlayer == null || seq != playbackSeq) return;
            if (ev.type == MediaPlayer.Event.Opening) {
                mediaPlayingEventReceived = false;
                if (pendingPausedFrameRefresh || isMuted || !volumeRampDone) {
                    try { mMediaPlayer.setVolume(0); } catch (Exception ignored) {}
                }
            } else if (ev.type == MediaPlayer.Event.Buffering || ev.type == MediaPlayer.Event.ESAdded) {
                if (pendingPausedFrameRefresh || isMuted || isDraggingSeek || isSwipeSeeking || !volumeRampDone) {
                    try { mMediaPlayer.setVolume(0); } catch (Exception ignored) {}
                }
            } else if (ev.type == MediaPlayer.Event.LengthChanged) {
                long len = ev.getLengthChanged();
                if (len > 0) {
                    totalLen = len;
                    seekBar.setMax((int) len);
                    tvRemainingTime.setText(formatEndTime(0, len));
                }
            } else if (ev.type == MediaPlayer.Event.TimeChanged) {
                long t = ev.getTimeChanged();
                long now = SystemClock.elapsedRealtime();
                if (usingExternalSubtitle && activeExternalCues != null && subtitleOverlay != null) {
                    long subTimeMs = Math.round((t - subDelayMs) * (subSpeedPercent / 100.0));
                    subtitleOverlay.setSubtitleText(SubtitleCueParser.findActiveText(activeExternalCues, subTimeMs));
                }
                if (seekCoordinator.shouldIgnoreTimeChanged(t, now)) {
                    return;
                }
                if (!isDraggingSeek) {
                    seekBar.setProgress((int) t);
                    tvCurrentTime.setText(fmt(t));
                    tvRemainingTime.setText(formatEndTime(t, totalLen));
                }
            } else if (ev.type == MediaPlayer.Event.Playing) {
                mediaPlayingEventReceived = true;
                isEnded = false;
                if (!pendingPausedFrameRefresh) {
                    isPausedByUser = false;
                    btnPlayPause.setImageResource(R.drawable.ic_pause);
                    updateMediaSessionState(PlaybackState.STATE_PLAYING);
                }
                applyPreferredLanguageTracks();
                if (audioDelayMs != 0L) {
                    try { mMediaPlayer.setAudioDelay(audioDelayMs * 1000L); } catch (Exception ignored) {}
                }
                if (subDelayMs != 0L) {
                    try { mMediaPlayer.setSpuDelay(subDelayMs * 1000L); } catch (Exception ignored) {}
                }
                long len = Math.max(totalLen, mMediaPlayer.getLength());
                if (len > 0 && len != totalLen) {
                    totalLen = len;
                    seekBar.setMax((int) len);
                }
                if (!pendingResumeApplied && pendingResumeMs > 0L && (len <= 0 || pendingResumeMs < len - 1000L)) {
                    pendingResumeApplied = true;
                    resumeSeekPending = false;
                    long curT = Math.max(0L, mMediaPlayer.getTime());
                    if (usedStartTimeOption && (curT >= 1500L || pendingResumeMs <= 6000L)) {
                        updateSeekUi(curT > 0L ? curT : pendingResumeMs, len);
                        volumeRampDone = true;
                        if (!pendingPausedFrameRefresh && !isMuted && !isDraggingSeek && !isSwipeSeeking) {
                            applyBoostedEqualizerForVolume(volumeBoost);
                            try { mMediaPlayer.setVolume(volumeBoost); } catch (Exception ignored) {}
                        }
                    } else {
                        SeekCoordinator.SeekAction action = seekCoordinator.requestSeek(
                                pendingResumeMs, len, SystemClock.elapsedRealtime(), true);
                        updateSeekUi(action.targetMs, len);
                        volumeRampDone = true;
                        try { mMediaPlayer.setTime(action.targetMs, true); } catch (Exception ignored) {}
                        if (!pendingPausedFrameRefresh && !isMuted && !isDraggingSeek && !isSwipeSeeking) {
                            restoreAudioAfterSeek(seq, ++seekAudioToken, 40L);
                        }
                    }
                } else {
                    pendingResumeApplied = true;
                    resumeSeekPending = false;
                    volumeRampDone = true;
                    if (!pendingPausedFrameRefresh && !isPausedByUser && !isMuted && !isDraggingSeek && !isSwipeSeeking) {
                        applyBoostedEqualizerForVolume(volumeBoost);
                        try { mMediaPlayer.setVolume(volumeBoost); } catch (Exception ignored) {}
                    }
                }
            } else if (ev.type == MediaPlayer.Event.Paused) {
                isPausedByUser = true;
                btnPlayPause.setImageResource(R.drawable.ic_play);
                updateMediaSessionState(PlaybackState.STATE_PAUSED);
                handler.removeCallbacks(hideRun);
            } else if (ev.type == MediaPlayer.Event.EndReached) {
                isPausedByUser = true;
                btnPlayPause.setImageResource(R.drawable.ic_play);
                updateMediaSessionState(PlaybackState.STATE_STOPPED);
                if (PlaylistHolder.currentList != null && PlaylistHolder.currentIndex >= 0 && PlaylistHolder.currentIndex < PlaylistHolder.currentList.size()) {
                    VideoItem fin = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
                    if (!fin.isVaultItem && fin.path != null) {
                        prefs.savePosition(fin.path, 0L);
                        prefs.setCompleted(fin.path, true);
                    }
                }
                if (sleepAtEnd) {
                    sleepAtEnd = false;
                    isEnded = true;
                    sleepStopRun.run();
                    return;
                }
                boolean hasNext = PlaylistHolder.currentIndex + 1 < PlaylistHolder.currentList.size();
                if (repeatMode == 1) {
                    playCurrentIndex();
                } else if (hasNext && (prefs.isAutoNext() || repeatMode == 2)) {
                    PlaylistHolder.currentIndex++;
                    playCurrentIndex();
                } else if (repeatMode == 2) {
                    PlaylistHolder.currentIndex = 0;
                    playCurrentIndex();
                } else if (sleepAtQueueEnd) {
                    sleepAtQueueEnd = false;
                    isEnded = true;
                    sleepStopRun.run();
                } else {
                    isEnded = true;
                }
            } else if (ev.type == MediaPlayer.Event.Vout && ev.getVoutCount() > 0) {
                voutReceived = true;
                handler.removeCallbacks(hwFallbackWatchdogRun);
                if (pendingPausedFrameRefresh && mMediaPlayer != null) {
                    pendingPausedFrameRefresh = false;
                    handler.removeCallbacks(pendingPausedFramePauseRun);
                    try { mMediaPlayer.pause(); } catch (Exception ignored) {}
                    isPausedByUser = true;
                    try { mMediaPlayer.setVolume(isMuted ? 0 : volumeBoost); } catch (Exception ignored) {}
                    if (btnPlayPause != null) btnPlayPause.setImageResource(R.drawable.ic_play);
                    updateMediaSessionState(PlaybackState.STATE_PAUSED);
                }
                if (prefs.getOrientationMode() == 0 && PlaylistHolder.currentIndex >= 0 && PlaylistHolder.currentIndex < PlaylistHolder.currentList.size()) {
                    VideoItem cur = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
                    if (cur.width <= 0 || cur.height <= 0) {
                        Media.VideoTrack vt = mMediaPlayer.getCurrentVideoTrack();
                        if (vt != null && vt.width > 0 && vt.height > 0) {
                            int vw = vt.width;
                            int vh = vt.height;
                            if (vt.orientation == Media.VideoTrack.Orientation.LeftTop
                                    || vt.orientation == Media.VideoTrack.Orientation.LeftBottom
                                    || vt.orientation == Media.VideoTrack.Orientation.RightTop
                                    || vt.orientation == Media.VideoTrack.Orientation.RightBottom) {
                                int tmp = vw;
                                vw = vh;
                                vh = tmp;
                            }
                            cur.width = vw;
                            cur.height = vh;
                            cur.orientationVerified = true;
                            int targetOrient = vh > vw
                                    ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                    : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
                            if (getRequestedOrientation() != targetOrient) {
                                setRequestedOrientation(targetOrient);
                            }
                        }
                    }
                }
            } else if (ev.type == MediaPlayer.Event.EncounteredError) {
                handler.removeCallbacks(hwFallbackWatchdogRun);
                if (!fallbackAttempted && activeDecoder != MediaProbeHelper.DECODER_SW
                        && prefs.isAutoHwToSwFallback()
                        && PlaylistHolder.currentIndex >= 0 && PlaylistHolder.currentIndex < PlaylistHolder.currentList.size()) {
                    triggerHwToSwFallback(PlaylistHolder.currentList.get(PlaylistHolder.currentIndex));
                } else {
                    Toast.makeText(this, "Playback error — try switching decoder in Tools", Toast.LENGTH_SHORT).show();
                }
            }
        });
        });
    }

    private void switchPrevVideo() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastSwitchAtMs < 160L) return;
        lastSwitchAtMs = now;
        if (PlaylistHolder.currentIndex > 0) {
            launchedFromResume = false;
            saveCurrentPos();
            PlaylistHolder.currentIndex--;
            playCurrentIndex();
        } else {
            showHud("First item in queue");
        }
    }

    private void switchNextVideo() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastSwitchAtMs < 160L) return;
        lastSwitchAtMs = now;
        if (PlaylistHolder.currentIndex + 1 < PlaylistHolder.currentList.size()) {
            launchedFromResume = false;
            saveCurrentPos();
            PlaylistHolder.currentIndex++;
            playCurrentIndex();
        } else {
            showHud("Last item in queue");
        }
    }

    private void setupButtons() {
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean u) {
                if (u) {
                    tvCurrentTime.setText(fmt(p));
                    tvRemainingTime.setText(formatEndTime(p, totalLen));
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastDragSeekDispatchMs >= 240L) {
                        lastDragSeekDispatchMs = now;
                        requestSeek(p, false, true, false);
                    }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {
                isDraggingSeek = true;
                lastDragSeekDispatchMs = 0L;
                volumeRampHandler.removeCallbacksAndMessages(null);
                seekVolumeHandler.removeCallbacksAndMessages(null);
                seekAudioToken++;
                if (mMediaPlayer != null) mMediaPlayer.setVolume(0);
                handler.removeCallbacks(hideRun);
            }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                isDraggingSeek = false;
                requestSeek(sb.getProgress(), true, true, true);
                scheduleHide();
            }
        });
        findViewById(R.id.btnPlayerBack).setOnClickListener(v -> finish());
        if (btnTopAudio != null) {
            btnTopAudio.setOnClickListener(v -> PlayerOverlayHelper.showAudioDrawer(this, this));
        }
        if (btnTopSub != null) {
            btnTopSub.setOnClickListener(v -> PlayerOverlayHelper.showSubtitleDrawer(this, this));
        }
        if (btnDecoderMode != null) {
            btnDecoderMode.setOnClickListener(v -> PlayerOverlayHelper.showDecoderDrawer(this, this));
        }
        if (btnTopPlayerMore != null) {
            btnTopPlayerMore.setOnClickListener(v -> {
                if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    PlayerOverlayHelper.showMoreDrawer(this, this);
                } else {
                    PlayerOverlayHelper.showPortraitThreeDotGrid(this, this);
                }
            });
        }
        attachQuickToolsTouchTracker(quickToolsContainer, false);
        attachQuickToolsTouchTracker(quickToolsScroll, false);
        attachQuickToolsTouchTracker(btnQuickToolsArrow, true);
        if (rightDrawerBackdrop != null) {
            rightDrawerBackdrop.setOnClickListener(v -> PlayerOverlayHelper.dismissRightDrawer(this, this));
        }
        if (rightDrawerScroll != null) {
            rightDrawerScroll.setOnClickListener(v -> {});
        }
        if (portraitMenuBackdrop != null) {
            portraitMenuBackdrop.setOnClickListener(v -> PlayerOverlayHelper.dismissPortraitGrid(this, this));
        }
        if (portraitMenuPanel != null) {
            portraitMenuPanel.setOnClickListener(v -> {});
        }

        btnPlayPause.setOnClickListener(v -> {
            if (mMediaPlayer != null) {
                if (!isPausedByUser) {
                    pausePlayback();
                } else {
                    resumePlayback();
                    scheduleHide();
                }
            }
        });

        findViewById(R.id.btnFullscreen).setOnClickListener(v -> {
            cycleAspectRatio();
            scheduleHide();
        });
        findViewById(R.id.btnFullscreen).setOnLongClickListener(v -> {
            toggleOrientation();
            scheduleHide();
            return true;
        });

        findViewById(R.id.btnPrevVideo).setOnClickListener(v -> { switchPrevVideo(); scheduleHide(); });
        findViewById(R.id.btnNextVideo).setOnClickListener(v -> { switchNextVideo(); scheduleHide(); });

        View.OnClickListener toggleTimeMode = v -> {
            boolean showRem = !prefs.isShowRemainingTime();
            prefs.setShowRemainingTime(showRem);
            long cur = mMediaPlayer != null ? seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime()) : 0L;
            long len = mMediaPlayer != null ? Math.max(totalLen, mMediaPlayer.getLength()) : totalLen;
            tvRemainingTime.setText(formatEndTime(cur, len));
            showHud(showRem ? "Showing remaining time" : "Showing total duration");
            scheduleHide();
        };
        tvCurrentTime.setOnClickListener(toggleTimeMode);
        tvRemainingTime.setOnClickListener(toggleTimeMode);

        if (btnStartOver != null) {
            btnStartOver.setOnClickListener(v -> {
                startOverAvailable = false;
                pendingResumeMs = 0L;
                pendingResumeApplied = true;
                resumeSeekPending = false;
                hideStartOverPill(true);
                requestSeek(0L, true, true, true);
                showHud("Started from beginning");
                if (controlsOverlay.getVisibility() == View.VISIBLE) {
                    scheduleHide();
                }
            });
        }

        btnLockScreen.setOnClickListener(v -> {
            isLocked = true;
            kidsLock = false;
            hideControlsImmediately();
            hideStartOverPill(false);
            showUnlockBtnTemporarily();
        });
        btnLockScreen.setOnLongClickListener(v -> {
            isLocked = true;
            kidsLock = true;
            hideControlsImmediately();
            hideStartOverPill(false);
            showUnlockBtnTemporarily();
            showHud("Kids Lock Active (Long-press to unlock)");
            return true;
        });

        btnUnlock.setOnClickListener(v -> {
            if (!kidsLock) {
                isLocked = false;
                handler.removeCallbacks(hideUnlockRun);
                btnUnlock.setVisibility(View.GONE);
                showControls();
            } else {
                showHud("Long-press lock to exit");
                showUnlockBtnTemporarily();
            }
        });
        btnUnlock.setOnLongClickListener(v -> {
            isLocked = false;
            kidsLock = false;
            handler.removeCallbacks(hideUnlockRun);
            btnUnlock.setVisibility(View.GONE);
            showControls();
            return true;
        });

        findViewById(R.id.btnPip).setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                try {
                    controlsOverlay.setVisibility(View.GONE);
                    PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder();
                    int w = mVideoLayout.getWidth();
                    int h = mVideoLayout.getHeight();
                    if (w > 0 && h > 0) {
                        float r = (float) w / h;
                        if (r >= 0.4184f && r <= 2.39f) builder.setAspectRatio(new Rational(w, h));
                    }
                    enterPictureInPictureMode(builder.build());
                } catch (Exception e) {
                    showHud("PiP unavailable");
                }
            } else {
                showHud("PiP not supported");
            }
        });
    }

    private void cycleDecoderSilently() {
        if (mMediaPlayer == null || PlaylistHolder.currentList.isEmpty()) return;
        int cur = activeDecoder > 0 ? activeDecoder : decoderMode;
        int next;
        if (cur == MediaProbeHelper.DECODER_HW || cur == MediaProbeHelper.DECODER_AUTO) {
            next = MediaProbeHelper.DECODER_HW_PLUS;
        } else if (cur == MediaProbeHelper.DECODER_HW_PLUS) {
            next = MediaProbeHelper.DECODER_SW;
        } else {
            next = MediaProbeHelper.DECODER_HW;
        }
        VideoItem it = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
        decoderMode = next;
        activeDecoder = next;
        prefs.setDecoderMode(next);
        if (it.path != null) prefs.setFileDecoderMode(it.path, -1);
        updateDecoderButtonText();

        long pos = seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime());
        String p = (it.isVaultItem && tempVaultFile != null) ? tempVaultFile.getAbsolutePath() : it.path;
        Boolean desiredPortrait = applyResolvedOrientation(it);
        RestoreContext ctx = captureCurrentRestoreContext(pos, !isPausedByUser, -1);
        startMediaInternal(p, it.path, it, currentProbe, ++playbackSeq, desiredPortrait, null, lastPreloadedSubs, ctx);
    }

    private void applyControlCustomizations() {
        if (prefs == null) return;
        applySingleControlTransform(seekBarRow, "seekbar");
        applySingleControlTransform(btnPlayPause, "play_pause");
        applySingleControlTransform(btnNextVideo, "next");
        applySingleControlTransform(btnPrevVideo, "prev");
        applySingleControlTransform(btnLockScreen, "lock");
        applySingleControlTransform(btnFullscreen, "aspect");
        applySingleControlTransform(btnPip, "pip");
        updateSubtitleHudClearance(false);
    }

    private void applySingleControlTransform(@Nullable View v, String key) {
        if (v == null || prefs == null) return;
        float scale = prefs.getControlScale(key);
        int dxDp = prefs.getControlOffsetX(key);
        int dyDp = prefs.getControlOffsetY(key);
        v.setScaleX(scale);
        v.setScaleY(scale);
        v.setTranslationX(UiHelper.dp(this, dxDp));
        v.setTranslationY(UiHelper.dp(this, dyDp));
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyOrientationHudLayout();
        applyResponsivePlayerPanelLayout();
        applyControlCustomizations();
        if (ratioMode == 7 && mMediaPlayer != null && mVideoLayout != null) {
            mVideoLayout.post(() -> {
                if (mMediaPlayer != null && mVideoLayout.getWidth() > 0 && mVideoLayout.getHeight() > 0) {
                    mMediaPlayer.setAspectRatio(mVideoLayout.getWidth() + ":" + mVideoLayout.getHeight());
                }
            });
        }
        applyVideoTransform();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            controlsOverlay.setVisibility(View.GONE);
            hideStartOverPill(false);
            btnUnlock.setVisibility(View.GONE);
        } else if (!isLocked) {
            showControls();
        }
    }

    private void showQueueDialog() {
        if (PlaylistHolder.currentList.isEmpty()) return;
        final int token = beginModal();
        BottomSheetDialog bs = new BottomSheetDialog(this);
        View root = getLayoutInflater().inflate(R.layout.sheet_queue, null);
        bs.setContentView(root);
        UiHelper.setupCompactPlayerSheet(bs);
        MaxHeightScrollView queueScroll = root.findViewById(R.id.queueScroll);
        UiHelper.capScrollHeight(queueScroll, 0.40f);

        TextView tvQTitle = root.findViewById(R.id.tvQueueTitle);
        ImageView btnQShuffle = root.findViewById(R.id.btnQueueShuffle);
        ImageView btnQLoop = root.findViewById(R.id.btnQueueLoop);
        TextView btnQClear = root.findViewById(R.id.btnQueueClear);
        LinearLayout container = root.findViewById(R.id.queueListContainer);

        int accent = prefs.getAccentColor();
        GradientDrawable activeChipBg = new GradientDrawable();
        activeChipBg.setColor(accent);
        activeChipBg.setCornerRadius(UiHelper.dp(this, 14));

        tvQTitle.setText("Playing Queue (" + (PlaylistHolder.currentIndex + 1) + "/" + PlaylistHolder.currentList.size() + ")");
        btnQLoop.setImageTintList(repeatMode > 0 ? ColorStateList.valueOf(accent) : null);

        TypedValue tvSel = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tvSel, true);
        int rowPadH = UiHelper.dp(this, 8);
        int rowPadV = UiHelper.dp(this, 6);
        int numW = UiHelper.dp(this, 24);
        int rowGap = UiHelper.dp(this, 3);
        int thumbW = UiHelper.dp(this, 60);
        int thumbH = UiHelper.dp(this, 36);
        int thumbGap = UiHelper.dp(this, 10);
        final float thumbRadius = UiHelper.dp(this, 6);

        final View[] activeRowHolder = new View[1];
        final Runnable[] rebuildHolder = new Runnable[1];
        rebuildHolder[0] = () -> {
            container.removeAllViews();
            activeRowHolder[0] = null;
            tvQTitle.setText("Playing Queue (" + (PlaylistHolder.currentIndex + 1) + "/" + PlaylistHolder.currentList.size() + ")");
            for (int i = 0; i < PlaylistHolder.currentList.size(); i++) {
                final int idx = i;
                VideoItem vi = PlaylistHolder.currentList.get(i);
                boolean active = (i == PlaylistHolder.currentIndex);

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(UiHelper.dp(this, 52));
                row.setPadding(rowPadH, rowPadV, rowPadH, rowPadV);
                if (active) {
                    row.setBackground(activeChipBg.getConstantState().newDrawable());
                    activeRowHolder[0] = row;
                } else {
                    row.setBackgroundResource(tvSel.resourceId);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(0, rowGap, 0, rowGap);
                row.setLayoutParams(lp);

                TextView num = new TextView(this);
                num.setText(active ? "▶" : String.valueOf(i + 1));
                num.setTextColor(active ? Color.WHITE : 0xFF858992);
                num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                num.setTypeface(Typeface.DEFAULT_BOLD);
                num.setGravity(Gravity.CENTER);
                row.addView(num, new LinearLayout.LayoutParams(numW, ViewGroup.LayoutParams.WRAP_CONTENT));

                FrameLayout thumbBox = new FrameLayout(this);
                thumbBox.setBackgroundColor(0xFF1B1D22);
                thumbBox.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), thumbRadius);
                    }
                });
                thumbBox.setClipToOutline(true);
                ImageView ivThumb = new ImageView(this);
                ivThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                ivThumb.setContentDescription(null);
                thumbBox.addView(ivThumb, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(thumbW, thumbH);
                tlp.setMargins(UiHelper.dp(this, 4), 0, thumbGap, 0);
                row.addView(thumbBox, tlp);
                VideoAdapter.loadThumbnail(this, vi, ivThumb);

                LinearLayout textCol = new LinearLayout(this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                TextView title = new TextView(this);
                title.setText(vi.title != null ? vi.title : "Video");
                title.setTextColor(active ? Color.WHITE : 0xFFF2F3F5);
                title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                title.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                title.setMaxLines(1);
                title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                textCol.addView(title);
                if (vi.duration > 0) {
                    TextView dur = new TextView(this);
                    dur.setText(fmt(vi.duration));
                    dur.setTextColor(active ? 0xFFF2F3F5 : 0xFFA1A4AC);
                    dur.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                    textCol.addView(dur);
                }
                row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                if (PlaylistHolder.currentList.size() > 1) {
                    TextView btnUp = makeQueueMiniBtn("▲", active ? Color.WHITE : 0xFFA1A4AC);
                    btnUp.setEnabled(i > 0);
                    btnUp.setAlpha(i > 0 ? 1f : 0.3f);
                    btnUp.setOnClickListener(v -> {
                        if (PlaylistHolder.moveItem(idx, idx - 1)) rebuildHolder[0].run();
                    });
                    row.addView(btnUp);

                    TextView btnDown = makeQueueMiniBtn("▼", active ? Color.WHITE : 0xFFA1A4AC);
                    btnDown.setEnabled(i < PlaylistHolder.currentList.size() - 1);
                    btnDown.setAlpha(i < PlaylistHolder.currentList.size() - 1 ? 1f : 0.3f);
                    btnDown.setOnClickListener(v -> {
                        if (PlaylistHolder.moveItem(idx, idx + 1)) rebuildHolder[0].run();
                    });
                    row.addView(btnDown);

                    if (!active) {
                        TextView btnRem = makeQueueMiniBtn("✕", 0xFFF04444);
                        btnRem.setOnClickListener(v -> {
                            if (PlaylistHolder.removeItem(idx)) rebuildHolder[0].run();
                        });
                        row.addView(btnRem);
                    }
                }

                row.setOnClickListener(v -> {
                    bs.dismiss();
                    if (idx != PlaylistHolder.currentIndex) {
                        saveCurrentPos();
                        PlaylistHolder.currentIndex = idx;
                        playCurrentIndex();
                    }
                });
                container.addView(row);
            }
        };
        rebuildHolder[0].run();

        if (queueScroll != null) {
            queueScroll.post(() -> {
                if (activeRowHolder[0] != null) {
                    int y = Math.max(0, activeRowHolder[0].getTop() - UiHelper.dp(this, 48));
                    queueScroll.scrollTo(0, y);
                }
            });
        }

        btnQShuffle.setOnClickListener(v -> {
            if (PlaylistHolder.currentList.size() > 1) {
                VideoItem cur = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
                Collections.shuffle(PlaylistHolder.currentList);
                PlaylistHolder.currentIndex = Math.max(0, PlaylistHolder.currentList.indexOf(cur));
                rebuildHolder[0].run();
                showHud("Queue Shuffled");
            }
        });
        btnQLoop.setOnClickListener(v -> {
            repeatMode = (repeatMode + 1) % 3;
            btnQLoop.setImageTintList(repeatMode > 0 ? ColorStateList.valueOf(accent) : null);
            showHud("Loop: " + new String[]{"Off", "One", "All"}[repeatMode]);
        });
        if (btnQClear != null) {
            btnQClear.setOnClickListener(v -> {
                if (PlaylistHolder.currentList.size() > 1) {
                    VideoItem cur = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
                    PlaylistHolder.currentList.clear();
                    PlaylistHolder.currentList.add(cur);
                    PlaylistHolder.currentIndex = 0;
                    rebuildHolder[0].run();
                    showHud("Cleared Upcoming Queue");
                }
            });
        }

        bs.setOnDismissListener(d -> endModal(token));
        bs.show();
    }

    private TextView makeQueueMiniBtn(String txt, int color) {
        TextView tv = new TextView(this);
        tv.setText(txt);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tv.setGravity(Gravity.CENTER);
        tv.setMinimumWidth(UiHelper.dp(this, 30));
        tv.setMinimumHeight(UiHelper.dp(this, 36));
        return tv;
    }

    private void showPlaybackMenu() {
        final int token = beginModal();
        BottomSheetDialog bs = new BottomSheetDialog(this);
        View root = getLayoutInflater().inflate(R.layout.sheet_playback_tools, null);
        bs.setContentView(root);
        UiHelper.setupCompactPlayerSheet(bs);
        UiHelper.capScrollHeight(root.findViewById(R.id.toolsScrollView), 0.44f);

        int accent = prefs.getAccentColor();
        GradientDrawable activeChipBg = new GradientDrawable();
        activeChipBg.setColor(accent);
        activeChipBg.setCornerRadius(UiHelper.dp(this, 16));

        VideoItem curItem = PlaylistHolder.currentIndex >= 0 && PlaylistHolder.currentIndex < PlaylistHolder.currentList.size()
                ? PlaylistHolder.currentList.get(PlaylistHolder.currentIndex) : null;
        int fileDec = curItem != null && curItem.path != null ? prefs.getFileDecoderMode(curItem.path) : -1;
        int shownDec = fileDec >= 0 ? fileDec : decoderMode;
        String[] decLabels = {"Auto", "HW", "HW+", "SW"};

        TextView tvSummary = root.findViewById(R.id.tvToolsSummary);
        tvSummary.setTextColor(0xFF78A9FF);
        tvSummary.setText(String.format(Locale.US, "%.2fx • %s", currentSpeed, decLabels[activeDecoder]));

        TextView[] decChips = {
                root.findViewById(R.id.chipDecAuto),
                root.findViewById(R.id.chipDecHw),
                root.findViewById(R.id.chipDecHwPlus),
                root.findViewById(R.id.chipDecSw)
        };
        for (int i = 0; i < decChips.length; i++) {
            final int mode = i;
            if (shownDec == mode) decChips[i].setBackground(activeChipBg.getConstantState().newDrawable());
            else decChips[i].setBackgroundResource(R.drawable.bg_chip_pill);
            decChips[i].setTextColor(0xFFF1F3F7);
            decChips[i].setOnClickListener(v -> {
                bs.dismiss();
                applyDecoderMode(mode, false);
            });
            decChips[i].setOnLongClickListener(v -> {
                bs.dismiss();
                applyDecoderMode(mode, true);
                return true;
            });
        }

        TextView chipNight = root.findViewById(R.id.chipToolNight);
        TextView chipMirror = root.findViewById(R.id.chipToolMirror);
        TextView chipLoop = root.findViewById(R.id.chipToolLoop);
        TextView chipShuffle = root.findViewById(R.id.chipToolShuffle);

        if (isNightMode) chipNight.setBackground(activeChipBg.getConstantState().newDrawable());
        else chipNight.setBackgroundResource(R.drawable.bg_chip_pill);
        chipNight.setOnClickListener(v -> {
            isNightMode = !isNightMode;
            nightOverlay.setVisibility(isNightMode ? View.VISIBLE : View.GONE);
            if (isNightMode) chipNight.setBackground(activeChipBg.getConstantState().newDrawable());
            else chipNight.setBackgroundResource(R.drawable.bg_chip_pill);
            showHud(isNightMode ? "Night Mode: ON" : "Night Mode: OFF");
        });

        if (isMirrored) chipMirror.setBackground(activeChipBg.getConstantState().newDrawable());
        else chipMirror.setBackgroundResource(R.drawable.bg_chip_pill);
        chipMirror.setOnClickListener(v -> {
            isMirrored = !isMirrored;
            applyVideoTransform();
            if (isMirrored) chipMirror.setBackground(activeChipBg.getConstantState().newDrawable());
            else chipMirror.setBackgroundResource(R.drawable.bg_chip_pill);
            showHud(isMirrored ? "Mirror Flip: ON" : "Mirror Flip: OFF");
        });

        String[] loopNames = {"Loop: Off", "Loop: One", "Loop: All"};
        chipLoop.setText(loopNames[repeatMode]);
        if (repeatMode > 0) chipLoop.setBackground(activeChipBg.getConstantState().newDrawable());
        else chipLoop.setBackgroundResource(R.drawable.bg_chip_pill);
        chipLoop.setOnClickListener(v -> {
            repeatMode = (repeatMode + 1) % 3;
            chipLoop.setText(loopNames[repeatMode]);
            if (repeatMode > 0) chipLoop.setBackground(activeChipBg.getConstantState().newDrawable());
            else chipLoop.setBackgroundResource(R.drawable.bg_chip_pill);
            showHud(loopNames[repeatMode]);
        });

        chipShuffle.setOnClickListener(v -> {
            if (PlaylistHolder.currentList.size() > 1) {
                VideoItem cur = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
                Collections.shuffle(PlaylistHolder.currentList);
                PlaylistHolder.currentIndex = Math.max(0, PlaylistHolder.currentList.indexOf(cur));
                showHud("Queue Shuffled");
            } else {
                showHud("Only 1 item in queue");
            }
        });

        LinearLayout list = root.findViewById(R.id.toolsActionList);
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_speed, "Playback Speed", String.format(Locale.US, "%.2fx", currentSpeed), false, this::showSpeedDialog);
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_fit_screen, "Aspect Ratio & Zoom", ASPECT_NAMES[ratioMode] + (Math.abs(zoomScale - 1.0f) > 0.03f ? " (" + Math.round(zoomScale * 100f) + "%)" : ""), false, () -> PlayerDialogsHelper.showAspectRatioPicker(this, this));
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_tune, "Picture, Rotation & Deinterlace", videoRotationDeg + "°", false, () -> PlayerDialogsHelper.showVideoAdjustSheet(this, this));
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_equalizer, "10-Band Equalizer", eqPresetIndex == 0 ? "Flat" : (eqPresetIndex < 0 ? "Custom" : MediaPlayer.Equalizer.getPresetName(eqPresetIndex - 1)), false, () -> PlayerDialogsHelper.showEqualizerSheet(this, this));
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_volume, "Audio Boost & Sync", volumeBoost + "% • " + audioDelayMs + "ms", false, this::showAudioEffectDialog);
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_sub, "Subtitle Style & Sync", prefs.getSubSize() + "sp • " + subDelayMs + "ms", false, this::showSubtitleToolsChoice);
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_customize, "Customize Controls Layout", "Size & position", false, () -> PlayerDialogsHelper.showCustomizeControlsLayoutSheet(this, this));
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_sleep, "Sleep Timer", sleepAtEnd ? "End of item" : sleepAtQueueEnd ? "End of queue" : "Set timer", false, () -> PlayerDialogsHelper.showSleepTimerSheet(this, this));
        if (curItem != null && !curItem.isVaultItem && curItem.path != null) {
            boolean done = prefs.isCompleted(curItem.path);
            UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_check_circle, done ? "Mark Unplayed" : "Mark Completed", done ? "Completed" : null, false, () -> {
                boolean next = !done;
                prefs.setCompleted(curItem.path, next);
                if (next) prefs.savePosition(curItem.path, 0L);
                showHud(next ? "Marked Completed" : "Marked Unplayed");
            });
            UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_tune, "Lock Decoder for This File Only", fileDec >= 0 ? decLabels[fileDec] : "Global", false, () -> showPerFileDecoderDialog(curItem));
        }
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_info, "Live Diagnostics & Codec Info", decLabels[activeDecoder], false, () -> PlayerDialogsHelper.showDiagnosticsDialog(this, this));
        UiHelper.addCompactSheetRow(this, list, bs, R.drawable.ic_settings, "Player Settings", "Gestures & preferences", false, () -> startActivity(new Intent(this, SettingsActivity.class)));

        bs.setOnDismissListener(d -> endModal(token));
        bs.show();
    }

    private void showPerFileDecoderDialog(VideoItem item) {
        final int token = beginModal();
        String[] opts = {"Use Global Setting", "Force Auto", "Force HW", "Force HW+", "Force SW"};
        int cur = prefs.getFileDecoderMode(item.path);
        int sel = cur < 0 ? 0 : cur + 1;
        AlertDialog dlg = UiHelper.showDialog(UiHelper.dialogBuilder(this)
                .setTitle("Decoder for This File")
                .setSingleChoiceItems(opts, sel, (d, w) -> {
                    prefs.setFileDecoderMode(item.path, w == 0 ? -1 : w - 1);
                    d.dismiss();
                    long pos = mMediaPlayer != null ? seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime()) : 0L;
                    Boolean dp = applyResolvedOrientation(item);
                    RestoreContext ctx = captureCurrentRestoreContext(pos, !isPausedByUser, -1);
                    startMediaInternal(item.path, item.path, item, currentProbe, ++playbackSeq, dp, null, lastPreloadedSubs, ctx);
                    showHud(opts[w]);
                })
                .setNegativeButton("Cancel", null));
        dlg.setOnDismissListener(d -> endModal(token));
    }

    private void showSubtitleToolsChoice() {
        final int token = beginModal();
        String[] opts = {"Subtitle Appearance (Size, Color, Box, Outline)", "Subtitle Synchronization (" + subDelayMs + " ms)", "Select Subtitle Track"};
        AlertDialog dlg = UiHelper.showDialog(UiHelper.dialogBuilder(this)
                .setTitle("Subtitles")
                .setItems(opts, (d, w) -> {
                    if (w == 0) PlayerDialogsHelper.showSubtitleAppearanceSheet(this, this);
                    else if (w == 1) showSubtitleDelayDialog();
                    else PlayerDialogsHelper.showTrackDialog(this, this, false);
                }));
        dlg.setOnDismissListener(d -> endModal(token));
    }

    private void applyDecoderMode(int mode, boolean onlyThisFile) {
        if (mMediaPlayer == null || PlaylistHolder.currentList.isEmpty()) return;
        VideoItem it = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
        if (onlyThisFile && it.path != null) {
            prefs.setFileDecoderMode(it.path, mode);
        } else {
            decoderMode = mode;
            prefs.setDecoderMode(mode);
            if (it.path != null) prefs.setFileDecoderMode(it.path, -1);
        }
        long pos = seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime());
        String p = (it.isVaultItem && tempVaultFile != null) ? tempVaultFile.getAbsolutePath() : it.path;
        Boolean desiredPortrait = applyResolvedOrientation(it);
        RestoreContext ctx = captureCurrentRestoreContext(pos, !isPausedByUser, -1);
        startMediaInternal(p, it.path, it, currentProbe, ++playbackSeq, desiredPortrait, null, lastPreloadedSubs, ctx);
        showHud((onlyThisFile ? "File Decoder: " : "Decoder: ") + new String[]{"Auto", "HW", "HW+", "SW"}[mode]);
    }

    private void toggleOrientation() {
        setRequestedOrientation(getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    private CheckBox makeDialogCheck(String text, boolean checked, View.OnClickListener click) {
        CheckBox cb = new CheckBox(this);
        cb.setText(text);
        cb.setTextColor(0xFFF2F3F5);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        cb.setButtonTintList(ColorStateList.valueOf(prefs.getAccentColor()));
        cb.setChecked(checked);
        cb.setMinimumHeight(UiHelper.dp(this, 44));
        int pH = UiHelper.dp(this, 8);
        int pV = UiHelper.dp(this, 8);
        cb.setPadding(pH, pV, pH, pV);
        cb.setOnClickListener(click);
        return cb;
    }

    private void showAudioEffectDialog() {
        final int token = beginModal();
        BottomSheetDialog bs = new BottomSheetDialog(this);
        View root = getLayoutInflater().inflate(R.layout.dialog_tracks, null);
        bs.setContentView(root);
        UiHelper.setupCompactPlayerSheet(bs);
        UiHelper.capScrollHeight(root.findViewById(R.id.trackScrollView), 0.55f);

        ((TextView) root.findViewById(R.id.tvDialogTitle)).setText("Audio Boost & Sync");
        root.findViewById(R.id.rowOpenExternal).setVisibility(View.GONE);
        LinearLayout list = root.findViewById(R.id.trackListContainer);

        int[] boosts = {100, 125, 150, 175, 200};
        String[] bNames = {"Volume 100% (Normal)", "Volume Boost 125%", "Volume Boost 150%", "Volume Boost 175%", "Volume Boost 200% (Max)"};
        for (int i = 0; i < boosts.length; i++) {
            int bv = boosts[i];
            list.addView(makeDialogCheck(bNames[i], volumeBoost == bv, v -> {
                volumeBoost = bv;
                prefs.setDefaultVolumeBoost(bv);
                isMuted = false;
                applyMuteState();
                bs.dismiss();
                showHud("Boost: " + volumeBoost + "%");
            }));
        }

        TextView syncLabel = root.findViewById(R.id.tvTrackSyncLabel);
        View btnMinus = root.findViewById(R.id.btnTrackSyncMinus);
        View btnPlus = root.findViewById(R.id.btnTrackSyncPlus);
        syncLabel.setText("Audio Sync: " + audioDelayMs + " ms");
        btnMinus.setOnClickListener(v -> {
            setAudioDelayMs(audioDelayMs - 100L);
            syncLabel.setText("Audio Sync: " + audioDelayMs + " ms");
            showHud("Audio Delay: " + audioDelayMs + " ms");
        });
        btnPlus.setOnClickListener(v -> {
            setAudioDelayMs(audioDelayMs + 100L);
            syncLabel.setText("Audio Sync: " + audioDelayMs + " ms");
            showHud("Audio Delay: " + audioDelayMs + " ms");
        });
        syncLabel.setOnClickListener(v -> {
            setAudioDelayMs(0L);
            syncLabel.setText("Audio Sync: 0 ms");
            showHud("Audio Sync Reset");
        });

        ((TextView) root.findViewById(R.id.tvTrackSettings)).setText("Equalizer & Audio Output Settings");
        root.findViewById(R.id.rowTrackSettings).setOnClickListener(v -> {
            bs.dismiss();
            PlayerDialogsHelper.showEqualizerSheet(this, this);
        });
        bs.setOnDismissListener(d -> endModal(token));
        bs.show();
    }

    private void showSpeedDialog() {
        final int token = beginModal();
        BottomSheetDialog bs = new BottomSheetDialog(this);
        View root = getLayoutInflater().inflate(R.layout.sheet_speed, null);
        bs.setContentView(root);
        UiHelper.setupCompactPlayerSheet(bs);

        int accent = 0xFF669DF6;
        GradientDrawable activeChipBg = new GradientDrawable();
        activeChipBg.setColor(accent);
        activeChipBg.setCornerRadius(UiHelper.dp(this, 14));

        TextView tvVal = root.findViewById(R.id.tvSpeedValue);
        SeekBar sb = root.findViewById(R.id.speedSeekBar);
        LinearLayout presetsRow = root.findViewById(R.id.speedPresetsRow);
        Switch swPitch = root.findViewById(R.id.swSpeedPitch);
        View btnMinus = root.findViewById(R.id.btnSpeedMinus);
        View btnPlus = root.findViewById(R.id.btnSpeedPlus);
        View btnClose = root.findViewById(R.id.btnSpeedClose);

        tvVal.setTextColor(accent);
        if (btnClose != null) btnClose.setOnClickListener(v -> bs.dismiss());

        if (swPitch != null) {
            boolean pOn = prefs.isPitchPreserveSpeed();
            swPitch.setChecked(pOn);
            swPitch.setThumbTintList(ColorStateList.valueOf(pOn ? 0xFFFFFFFF : 0xFFE4E7EE));
            swPitch.setTrackTintList(ColorStateList.valueOf(pOn ? 0xFF4F8DF7 : 0xFF34373E));
            swPitch.setOnCheckedChangeListener((b, chk) -> {
                swPitch.setThumbTintList(ColorStateList.valueOf(chk ? 0xFFFFFFFF : 0xFFE4E7EE));
                swPitch.setTrackTintList(ColorStateList.valueOf(chk ? 0xFF4F8DF7 : 0xFF2A2E3B));
                prefs.raw().edit().putBoolean("pitch_preserve", chk).apply();
                showHud(chk ? "Pitch Preservation: ON" : "Pitch Preservation: OFF");
            });
        }

        final float[] presetVals = {0.5f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f};
        final TextView[] chips = new TextView[presetVals.length];
        Runnable syncSpeedUi = () -> {
            sb.setProgress(Math.max(0, Math.min(75, Math.round((currentSpeed - 0.25f) / 0.05f))));
            tvVal.setText(String.format(Locale.US, "%.2fx", currentSpeed));
            for (int i = 0; i < chips.length; i++) {
                if (chips[i] == null) continue;
                boolean isCur = Math.abs(currentSpeed - presetVals[i]) < 0.03f;
                if (isCur) chips[i].setBackground(activeChipBg.getConstantState().newDrawable());
                else chips[i].setBackgroundResource(R.drawable.bg_chip_pill);
            }
            refreshQuickTools();
        };

        for (int i = 0; i < presetVals.length; i++) {
            float pv = presetVals[i];
            TextView chip = new TextView(this);
            chip.setText(String.format(Locale.US, "%.2gx", pv));
            chip.setTextColor(0xFFF1F3F7);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UiHelper.dp(this, 32), 1f);
            int marginH = UiHelper.dp(this, 2);
            lp.setMargins(marginH, 0, marginH, 0);
            chip.setOnClickListener(v -> {
                currentSpeed = pv;
                if (mMediaPlayer != null) mMediaPlayer.setRate(pv);
                prefs.setDefaultSpeed(pv);
                syncSpeedUi.run();
            });
            chips[i] = chip;
            presetsRow.addView(chip, lp);
        }
        syncSpeedUi.run();

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                currentSpeed = 0.25f + (progress * 0.05f);
                tvVal.setText(String.format(Locale.US, "%.2fx", currentSpeed));
                if (fromUser && mMediaPlayer != null) mMediaPlayer.setRate(currentSpeed);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                prefs.setDefaultSpeed(currentSpeed);
                syncSpeedUi.run();
            }
        });

        if (btnMinus != null) {
            btnMinus.setOnClickListener(v -> {
                currentSpeed = Math.max(0.25f, Math.round((currentSpeed - 0.05f) * 20f) / 20f);
                if (mMediaPlayer != null) mMediaPlayer.setRate(currentSpeed);
                prefs.setDefaultSpeed(currentSpeed);
                syncSpeedUi.run();
            });
        }
        if (btnPlus != null) {
            btnPlus.setOnClickListener(v -> {
                currentSpeed = Math.min(4.0f, Math.round((currentSpeed + 0.05f) * 20f) / 20f);
                if (mMediaPlayer != null) mMediaPlayer.setRate(currentSpeed);
                prefs.setDefaultSpeed(currentSpeed);
                syncSpeedUi.run();
            });
        }

        root.findViewById(R.id.btnSpeedReset).setOnClickListener(v -> {
            currentSpeed = 1.0f;
            if (mMediaPlayer != null) mMediaPlayer.setRate(1.0f);
            prefs.setDefaultSpeed(1.0f);
            syncSpeedUi.run();
        });

        bs.setOnDismissListener(d2 -> endModal(token));
        bs.show();
    }

    private void showSubtitleDelayDialog() {
        final int token = beginModal();
        String[] dl = {"-500 ms", "-100 ms", "0 ms (Reset)", "+100 ms", "+500 ms"};
        long[] dv = {-500, -100, 0, 100, 500};
        AlertDialog dlg = UiHelper.showDialog(UiHelper.dialogBuilder(this)
                .setTitle("Subtitle Sync (" + subDelayMs + " ms)")
                .setItems(dl, (d, k) -> {
                    subDelayMs = dv[k] == 0 ? 0 : subDelayMs + dv[k];
                    if (mMediaPlayer != null) mMediaPlayer.setSpuDelay(subDelayMs * 1000L);
                    showHud("Sub Delay: " + subDelayMs + "ms");
                }));
        dlg.setOnDismissListener(d -> endModal(token));
    }

    @Override
    protected void onActivityResult(int req, int res, @Nullable Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null || mMediaPlayer == null) return;
        Uri uri = data.getData();
        String name = resolveDisplayName(uri);
        if (req == 202) {
            if (!name.contains(".")) name += ".srt";
            final String finalName = name;
            File copied = copyUriToCache(uri, "ext_sub_" + System.currentTimeMillis() + "_" + name);
            if (copied != null) {
                if (tempSubFile != null && tempSubFile.exists()) tempSubFile.delete();
                tempSubFile = copied;
                final int seq = playbackSeq;
                playerBgExec.execute(() -> {
                    List<SubtitleCueParser.Cue> parsed = SubtitleCueParser.parse(copied, prefs.getSubEncoding());
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed() || mMediaPlayer == null || seq != playbackSeq) return;
                        if (!parsed.isEmpty()) {
                            activeExternalCues = parsed;
                            externalSubtitleName = finalName;
                            usingExternalSubtitle = true;
                            try { mMediaPlayer.setSpuTrack(-1); } catch (Exception ignored) {}
                        } else {
                            activeExternalCues = null;
                            usingExternalSubtitle = false;
                            mMediaPlayer.addSlave(Media.Slave.Type.Subtitle, Uri.fromFile(copied), true);
                        }
                        showHud("Subtitle loaded");
                    });
                });
            } else {
                mMediaPlayer.addSlave(Media.Slave.Type.Subtitle, uri, true);
                showHud("Subtitle loaded");
            }
        } else if (req == 203) {
            File copied = copyUriToCache(uri, "ext_aud_" + System.currentTimeMillis() + "_" + name);
            if (copied != null) {
                if (tempAudioFile != null && tempAudioFile.exists()) tempAudioFile.delete();
                tempAudioFile = copied;
                mMediaPlayer.addSlave(Media.Slave.Type.Audio, Uri.fromFile(copied), true);
            } else {
                mMediaPlayer.addSlave(Media.Slave.Type.Audio, uri, true);
            }
            showHud("Audio track loaded");
        }
    }

    private static final String[] ASPECT_NAMES = {"Best Fit", "16:9", "4:3", "1:1", "21:9 Cinema", "18:9", "Crop (Fill)", "Stretch"};

    private void applyRatioMode() {
        if (mMediaPlayer == null) return;
        switch (ratioMode) {
            case 0: mMediaPlayer.setAspectRatio(null); mMediaPlayer.setScale(0); break;
            case 1: mMediaPlayer.setAspectRatio("16:9"); mMediaPlayer.setScale(0); break;
            case 2: mMediaPlayer.setAspectRatio("4:3"); mMediaPlayer.setScale(0); break;
            case 3: mMediaPlayer.setAspectRatio("1:1"); mMediaPlayer.setScale(0); break;
            case 4: mMediaPlayer.setAspectRatio("21:9"); mMediaPlayer.setScale(0); break;
            case 5: mMediaPlayer.setAspectRatio("18:9"); mMediaPlayer.setScale(0); break;
            case 6:
                mMediaPlayer.setAspectRatio(null);
                mMediaPlayer.setScale(0);
                break;
            case 7:
            default:
                if (mVideoLayout != null && mVideoLayout.getWidth() > 0 && mVideoLayout.getHeight() > 0) {
                    mMediaPlayer.setAspectRatio(mVideoLayout.getWidth() + ":" + mVideoLayout.getHeight());
                }
                mMediaPlayer.setScale(0);
                break;
        }
        applyVideoTransform();
    }

    private void cycleAspectRatio() {
        if (mMediaPlayer == null) return;
        ratioMode = (ratioMode + 1) % ASPECT_NAMES.length;
        zoomScale = 1.0f;
        applyRatioMode();
        showHud("Ratio: " + ASPECT_NAMES[ratioMode]);
    }

    private void applyVideoTransform() {
        if (mVideoLayout == null) return;
        mVideoLayout.setRotation(videoRotationDeg);
        float fitFactor = 1.0f;
        if ((videoRotationDeg == 90 || videoRotationDeg == 270) && mVideoLayout.getWidth() > 0 && mVideoLayout.getHeight() > 0) {
            float lw = mVideoLayout.getWidth();
            float lh = mVideoLayout.getHeight();
            fitFactor = Math.min(lw / lh, lh / lw);
        }
        float cropZoom = (ratioMode == 6 && Math.abs(zoomScale - 1.0f) <= 0.02f) ? 1.35f : zoomScale;
        mVideoLayout.setScaleX((isMirrored ? -1f : 1f) * fitFactor * cropZoom);
        mVideoLayout.setScaleY(fitFactor * cropZoom);
    }

    private float getBaseFitScale() {
        if (mVideoLayout == null || mMediaPlayer == null) return 0f;
        int lw = mVideoLayout.getWidth();
        int lh = mVideoLayout.getHeight();
        if (lw <= 0 || lh <= 0) return 0f;
        int vw = 0, vh = 0;
        if (PlaylistHolder.currentIndex >= 0 && PlaylistHolder.currentIndex < PlaylistHolder.currentList.size()) {
            VideoItem cur = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
            vw = cur.width;
            vh = cur.height;
        }
        if (vw <= 0 || vh <= 0) {
            Media.VideoTrack vt = mMediaPlayer.getCurrentVideoTrack();
            if (vt != null && vt.width > 0 && vt.height > 0) {
                vw = vt.width;
                vh = vt.height;
                if (vt.orientation == Media.VideoTrack.Orientation.LeftTop
                        || vt.orientation == Media.VideoTrack.Orientation.LeftBottom
                        || vt.orientation == Media.VideoTrack.Orientation.RightTop
                        || vt.orientation == Media.VideoTrack.Orientation.RightBottom) {
                    int tmp = vw;
                    vw = vh;
                    vh = tmp;
                }
            }
        }
        if (vw <= 0 || vh <= 0) return 0f;
        return Math.min(lw / (float) vw, lh / (float) vh);
    }

    private SurfaceView findVideoSurfaceView(View v) {
        if (v instanceof SurfaceView) {
            SurfaceView sv = (SurfaceView) v;
            if (sv.getWidth() > 0 && sv.getHolder().getSurface().isValid()) return sv;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                SurfaceView s = findVideoSurfaceView(vg.getChildAt(i));
                if (s != null) return s;
            }
        }
        return null;
    }

    private void takeScreenshot() {
        try {
            SurfaceView sv = findVideoSurfaceView(mVideoLayout);
            if (sv == null || sv.getWidth() <= 0 || !sv.getHolder().getSurface().isValid()) {
                Toast.makeText(this, "Screenshot unavailable", Toast.LENGTH_SHORT).show();
                return;
            }
            Bitmap bmp = Bitmap.createBitmap(sv.getWidth(), sv.getHeight(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(sv, bmp, res -> {
                if (res == PixelCopy.SUCCESS) {
                    try {
                        ContentValues cv = new ContentValues();
                        cv.put(MediaStore.Images.Media.DISPLAY_NAME, "SuiiPlayer_" + System.currentTimeMillis() + ".jpg");
                        cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/SuiiPlayer");
                        }
                        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                        if (uri != null) {
                            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                                if (os != null) {
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 95, os);
                                    Toast.makeText(this, "Saved to Pictures/SuiiPlayer", Toast.LENGTH_SHORT).show();
                                }
                            }
                        }
                    } catch (Exception ignored) {}
                } else {
                    Toast.makeText(this, "Screenshot failed", Toast.LENGTH_SHORT).show();
                }
            }, handler);
        } catch (Exception e) {
            Toast.makeText(this, "Screenshot failed", Toast.LENGTH_SHORT).show();
        }
    }

    private void setupGestures() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        ScaleGestureDetector sgd = new ScaleGestureDetector(this, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                if (!prefs.isGesturePinch() || isLocked || mMediaPlayer == null) return false;
                float sens = prefs.getPinchSensitivity();
                float adjFactor = Math.max(0.5f, 1.0f + (d.getScaleFactor() - 1.0f) * sens);
                zoomScale = Math.max(0.5f, Math.min(4.0f, zoomScale * adjFactor));
                applyVideoTransform();
                showHud("Zoom: " + Math.round(zoomScale * 100f) + "%");
                return true;
            }
        });
        GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                handleSingleTapSurface();
                return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e) {
                if (isLocked || !prefs.isGestureDblTap() || mMediaPlayer == null) return true;
                float x = e.getX(), w = Math.max(1, findViewById(R.id.touchOverlay).getWidth());
                long step = prefs.getSeekSec() * 1000L;
                long now = SystemClock.elapsedRealtime();
                long basePos = seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), now);
                if (x < w * 0.35f) {
                    if (now < dblTapExpireAt && dblTapDir == -1) dblTapAccumMs += step;
                    else { dblTapDir = -1; dblTapAccumMs = step; }
                    dblTapExpireAt = now + 750L;
                    long tgt = Math.max(0, basePos - step);
                    seekToPosition(tgt);
                    showSideSeekHud(false, "-" + (dblTapAccumMs / 1000L) + "s");
                } else if (x > w * 0.65f) {
                    if (now < dblTapExpireAt && dblTapDir == 1) dblTapAccumMs += step;
                    else { dblTapDir = 1; dblTapAccumMs = step; }
                    dblTapExpireAt = now + 750L;
                    long maxL = Math.max(totalLen, mMediaPlayer.getLength());
                    long tgt = maxL > 0 ? Math.min(maxL, basePos + step) : basePos + step;
                    seekToPosition(tgt);
                    showSideSeekHud(true, "+" + (dblTapAccumMs / 1000L) + "s");
                } else {
                    if (!isPausedByUser) {
                        pausePlayback();
                        showHud("Pause");
                    } else {
                        resumePlayback();
                        showHud("Play");
                    }
                }
                return true;
            }
            @Override public void onLongPress(MotionEvent e) {
                if (!isLocked && prefs.isGestureLongPress() && mMediaPlayer != null) {
                    isLongPressing = true;
                    float lpSpeed = prefs.getLongPressSpeed();
                    mMediaPlayer.setRate(lpSpeed);
                    tvFastBadge.setText(String.format(Locale.US, "%.2gx Fast Play", lpSpeed));
                    tvFastBadge.setVisibility(View.VISIBLE);
                }
            }
        });

        findViewById(R.id.touchOverlay).setOnTouchListener(new View.OnTouchListener() {
            float sx, sy, sb, startVolPct;
            int mode = 0;
            long startTimePos = 0, lastSwipeTarget = 0;
            boolean wasPinching = false;

            @Override public boolean onTouch(View v, MotionEvent e) {
                sgd.onTouchEvent(e);
                if (e.getPointerCount() > 1 || sgd.isInProgress()) {
                    wasPinching = true;
                    mode = 0;
                    if (isLongPressing) {
                        isLongPressing = false;
                        if (mMediaPlayer != null) mMediaPlayer.setRate(currentSpeed);
                        tvFastBadge.setVisibility(View.GONE);
                    }
                    return true;
                }
                gd.onTouchEvent(e);
                if (e.getAction() == MotionEvent.ACTION_UP && isLongPressing) {
                    isLongPressing = false;
                    if (mMediaPlayer != null) mMediaPlayer.setRate(currentSpeed);
                    tvFastBadge.setVisibility(View.GONE);
                }
                if (isLocked || mMediaPlayer == null) return true;
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    wasPinching = false;
                    sx = e.getX(); sy = e.getY(); mode = 0;
                    int mv = am != null ? Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) : 15;
                    int sv = am != null ? am.getStreamVolume(AudioManager.STREAM_MUSIC) : 0;
                    startVolPct = Math.round((sv / (float) mv) * 100f) + Math.max(0, volumeBoost - 100);
                    float b = getWindow().getAttributes().screenBrightness;
                    if (b < 0f) {
                        try {
                            int sysB = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
                            sb = Math.max(0.01f, Math.min(1f, sysB / 255f));
                        } catch (Exception ignored) {
                            sb = 0.5f;
                        }
                    } else {
                        sb = b;
                    }
                    startTimePos = seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime());
                    lastSwipeTarget = startTimePos;
                    return true;
                }
                if (wasPinching) {
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) wasPinching = false;
                    return true;
                }
                int w = Math.max(1, v.getWidth()), h = Math.max(1, v.getHeight());
                long spanMs = prefs.getSwipeSeekSpanSec() * 1000L;
                float sens = prefs.getVerticalSensitivity();
                if (action == MotionEvent.ACTION_MOVE) {
                    float dx = e.getX() - sx, dy = sy - e.getY();
                    if (mode == 0 && (Math.abs(dx) > 28 || Math.abs(dy) > 22)) {
                        if (Math.abs(dy) > Math.abs(dx)) {
                            int touchSide = sx < w / 2f ? 0 : 1;
                            if (prefs.isGestureVol() && touchSide == prefs.getVolumeSide()) mode = 2;
                            else if (prefs.isGestureBright() && touchSide == prefs.getBrightSide()) mode = 1;
                        } else if (prefs.isGestureSwipeSeek()) {
                            mode = 3;
                            isSwipeSeeking = true;
                            lastDragSeekDispatchMs = 0L;
                            volumeRampHandler.removeCallbacksAndMessages(null);
                            seekVolumeHandler.removeCallbacksAndMessages(null);
                            seekAudioToken++;
                            if (mMediaPlayer != null) mMediaPlayer.setVolume(0);
                        }
                    }
                    if (mode == 1) {
                        float nb = Math.max(0.01f, Math.min(1f, sb + (dy / h) * sens));
                        WindowManager.LayoutParams lp = getWindow().getAttributes();
                        lp.screenBrightness = nb;
                        getWindow().setAttributes(lp);
                        showTopHud(false, Math.round(nb * 100));
                    } else if (mode == 2 && am != null) {
                        if (isMuted) {
                            isMuted = false;
                            applyMuteState();
                        }
                        int mv = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                        int effPct = Math.max(0, Math.min(200, Math.round(startVolPct + (dy / h) * sens * 140f)));
                        if (effPct <= 100) {
                            int nv = Math.max(0, Math.min(mv, Math.round((effPct / 100f) * mv)));
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, nv, 0);
                            if (volumeBoost != 100) {
                                volumeBoost = 100;
                                applyBoostedEqualizerForVolume(100);
                                mMediaPlayer.setVolume(100);
                            }
                        } else {
                            am.setStreamVolume(AudioManager.STREAM_MUSIC, mv, 0);
                            if (volumeBoost != effPct) {
                                volumeBoost = effPct;
                                applyBoostedEqualizerForVolume(effPct);
                                mMediaPlayer.setVolume(effPct);
                            }
                        }
                        showTopHud(true, effPct);
                    } else if (mode == 3) {
                        long dt = (long) ((dx / w) * spanMs), maxL = Math.max(totalLen, mMediaPlayer.getLength());
                        lastSwipeTarget = maxL > 0 ? Math.max(0, Math.min(maxL, startTimePos + dt)) : Math.max(0, startTimePos + dt);
                        showSeekHud(lastSwipeTarget, lastSwipeTarget - startTimePos);
                        updateSeekUi(lastSwipeTarget, maxL);
                        long now = SystemClock.elapsedRealtime();
                        if (now - lastDragSeekDispatchMs >= 240L) {
                            lastDragSeekDispatchMs = now;
                            requestSeek(lastSwipeTarget, false, true, false);
                        }
                    }
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    if (mode == 3) {
                        isSwipeSeeking = false;
                        requestSeek(lastSwipeTarget, true, true, true);
                    }
                    if (mode != 0) {
                        handler.removeCallbacks(hideHudRun);
                        handler.postDelayed(hideHudRun, 450);
                        if (controlsOverlay != null && controlsOverlay.getVisibility() == View.VISIBLE) {
                            scheduleHide();
                        }
                    }
                }
                return true;
            }
        });
    }

    private void showSideSeekHud(boolean right, String text) {
        handler.removeCallbacks(hideHudRun);
        topHudPill.setVisibility(View.GONE);
        seekHudContainer.setVisibility(View.GONE);
        tvGestureHud.setVisibility(View.GONE);
        if (right) {
            tvLeftSeekHud.setVisibility(View.GONE);
            tvRightSeekHud.setText(text);
            tvRightSeekHud.setVisibility(View.VISIBLE);
        } else {
            tvRightSeekHud.setVisibility(View.GONE);
            tvLeftSeekHud.setText(text);
            tvLeftSeekHud.setVisibility(View.VISIBLE);
        }
        handler.postDelayed(hideHudRun, 750);
    }

    private void showTopHud(boolean isVol, int pct) {
        handler.removeCallbacks(hideHudRun);
        int maxPct = isVol ? 200 : 100;
        int clamped = Math.max(0, Math.min(maxPct, pct));
        topHudPill.setVisibility(View.VISIBLE);
        seekHudContainer.setVisibility(View.GONE);
        tvGestureHud.setVisibility(View.GONE);
        tvLeftSeekHud.setVisibility(View.GONE);
        tvRightSeekHud.setVisibility(View.GONE);
        tvTopHudPercent.setText(clamped + "%");
        ivTopHudIcon.setImageResource(isVol ? (clamped == 0 ? R.drawable.ic_mute : R.drawable.ic_volume) : R.drawable.ic_brightness);
        handler.postDelayed(hideHudRun, 700);
    }

    private void showSeekHud(long targetMs, long deltaMs) {
        handler.removeCallbacks(hideHudRun);
        seekHudContainer.setVisibility(View.VISIBLE);
        topHudPill.setVisibility(View.GONE);
        tvGestureHud.setVisibility(View.GONE);
        tvLeftSeekHud.setVisibility(View.GONE);
        tvRightSeekHud.setVisibility(View.GONE);
        tvSeekTarget.setText(fmt(targetMs));
        tvSeekDelta.setText("[" + (deltaMs >= 0 ? "+" : "-") + fmt(Math.abs(deltaMs)) + "]");
        handler.postDelayed(hideHudRun, 800);
    }

    private void handleSingleTapSurface() {
        if (PlayerOverlayHelper.isAnyOverlayOpen(this)) {
            PlayerOverlayHelper.dismissAllOverlays(this, this);
            return;
        }
        if (isLocked) {
            if (btnUnlock.getVisibility() == View.VISIBLE) {
                handler.removeCallbacks(hideUnlockRun);
                btnUnlock.setVisibility(View.GONE);
            } else {
                showUnlockBtnTemporarily();
            }
            return;
        }
        if (!prefs.isGestureTap()) return;
        if (controlsOverlay.getVisibility() == View.VISIBLE) {
            hideControlsOnTap();
        } else {
            showControls();
        }
    }

    private void showUnlockBtnTemporarily() {
        handler.removeCallbacks(hideUnlockRun);
        btnUnlock.setVisibility(View.VISIBLE);
        handler.postDelayed(hideUnlockRun, 3000L);
    }

    private void showControls() {
        if (isModalOpen || isLocked || PlayerOverlayHelper.isAnyOverlayOpen(this)) return;
        handler.removeCallbacks(hideRun);
        showSystemBars();
        if (controlsOverlay != null) {
            controlsOverlay.animate().cancel();
            controlsOverlay.setAlpha(0f);
            controlsOverlay.setVisibility(View.VISIBLE);
        }
        updateSubtitleHudClearanceForState(true, true);
        updateStartOverPosition(true);
        if (controlsOverlay != null) {
            controlsOverlay.animate()
                    .alpha(1f)
                    .setDuration(130L)
                    .setStartDelay(70L)
                    .start();
        }
        scheduleHide();
    }

    @Override
    public void showHud(String t) {
        handler.removeCallbacks(hideHudRun);
        tvGestureHud.setText(t);
        tvGestureHud.setVisibility(View.VISIBLE);
        topHudPill.setVisibility(View.GONE);
        seekHudContainer.setVisibility(View.GONE);
        tvLeftSeekHud.setVisibility(View.GONE);
        tvRightSeekHud.setVisibility(View.GONE);
        handler.postDelayed(hideHudRun, 800);
    }

    private void scheduleHide() {
        handler.removeCallbacks(hideRun);
        handler.postDelayed(hideRun, prefs.getAutoHideMs());
    }

    private String fmt(long ms) {
        if (ms <= 0) return "00:00";
        long s = ms / 1000, hr = s / 3600, m = (s % 3600) / 60, sc = s % 60;
        return hr > 0 ? String.format(Locale.US, "%d:%02d:%02d", hr, m, sc) : String.format(Locale.US, "%02d:%02d", m, sc);
    }

    private void saveCurrentPos() {
        if (mMediaPlayer != null && PlaylistHolder.currentList != null && PlaylistHolder.currentIndex >= 0 && PlaylistHolder.currentIndex < PlaylistHolder.currentList.size()) {
            VideoItem vi = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
            if (!vi.isVaultItem && vi.path != null) {
                long rawTime = mMediaPlayer.getTime();
                long t = seekCoordinator.getAnchorTime(rawTime, SystemClock.elapsedRealtime());
                long len = Math.max(totalLen, vi.duration);
                if (rawTime < 0 && t == 0) return;
                if (len > 3000 && t >= len - 1500) {
                    prefs.savePosition(vi.path, 0L);
                    prefs.setCompleted(vi.path, true);
                } else {
                    prefs.savePosition(vi.path, t);
                }
            }
        }
    }

    private void cleanupVaultPlay() {
        if (activeVaultItem != null) { vaultManager.reLockIfNeeded(activeVaultItem); activeVaultItem = null; }
        if (tempVaultFile != null && tempVaultFile.exists()) tempVaultFile.delete();
        tempVaultFile = null;
    }

    // --- PlayerDialogsHelper.Host implementation ---
    @Override public PrefsManager getPrefs() { return prefs; }
    @Override public MediaPlayer getMediaPlayer() { return mMediaPlayer; }
    @Override public long getCurrentPositionMs() {
        return mMediaPlayer != null ? seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime()) : 0L;
    }
    @Override public long getTotalLengthMs() {
        return mMediaPlayer != null ? Math.max(totalLen, mMediaPlayer.getLength()) : totalLen;
    }
    @Override public VideoItem getCurrentItem() {
        if (PlaylistHolder.currentList == null || PlaylistHolder.currentIndex < 0 || PlaylistHolder.currentIndex >= PlaylistHolder.currentList.size()) return null;
        return PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
    }
    @Override public void seekImmediate(long posMs) {
        requestSeek(posMs, true, true, true);
        showHud("Jumped to " + fmt(posMs));
    }
    @Override public void applyEqualizer(MediaPlayer.Equalizer eq, int presetIdx) {
        eqPresetIndex = presetIdx;
        lastAppliedEqHash = Integer.MIN_VALUE;
        if (mMediaPlayer != null) {
            if (volumeBoost > 100 && !isMuted) {
                applyBoostedEqualizerForVolume(volumeBoost);
            } else {
                mMediaPlayer.setEqualizer(eq);
            }
        }
    }
    @Override public void onSubtitleStyleChanged() {
        if (subtitleOverlay != null) subtitleOverlay.applyAppearance();
        if (!usingExternalSubtitle) {
            rebuildLibVlcAndResume("Subtitle Style Applied");
        } else {
            showHud("Subtitle Style Applied");
        }
    }
    @Override public void onSubtitlePreviewChanged() {
        if (subtitleOverlay != null) subtitleOverlay.applyAppearance();
    }
    @Override public void onControlsLayoutChanged() {
        applyControlCustomizations();
    }
    @Override public void onVideoFilterChanged() {
        rebuildLibVlcAndResume("Picture Filters Updated");
    }
    @Override public void onVideoRotationChanged(int degrees) {
        videoRotationDeg = degrees % 360;
        applyVideoTransform();
    }
    @Override public void scheduleSleepTimer(long delayMs, boolean atEndOfVideo, boolean atEndOfQueue) {
        handler.removeCallbacks(sleepStopRun);
        sleepAtEnd = atEndOfVideo;
        sleepAtQueueEnd = atEndOfQueue;
        if (!atEndOfVideo && !atEndOfQueue && delayMs > 0L) {
            handler.postDelayed(sleepStopRun, delayMs);
        }
    }
    @Override public void cancelSleepTimer() {
        handler.removeCallbacks(sleepStopRun);
        sleepAtEnd = false;
        sleepAtQueueEnd = false;
    }
    @Override public boolean isSleepAtEnd() { return sleepAtEnd; }
    @Override public boolean isSleepAtQueueEnd() { return sleepAtQueueEnd; }
    @Override public int getVideoRotationDeg() { return videoRotationDeg; }
    @Override public String buildDiagnosticsText() {
        return MediaProbeHelper.buildDiagnosticsText(
                getCurrentItem(), currentProbe, mCurrentMedia, activeDecoder,
                decoderMode, prefs.getAudioOutputMode(), currentSpeed);
    }
    @Override public String formatTime(long ms) { return fmt(ms); }
    @Override public long getAudioDelayMs() { return audioDelayMs; }
    @Override public void setAudioDelayMs(long ms) {
        audioDelayMs = ms;
        if (mMediaPlayer != null) mMediaPlayer.setAudioDelay(audioDelayMs * 1000L);
    }
    @Override public long getSubDelayMs() { return subDelayMs; }
    @Override public void setSubDelayMs(long ms) {
        subDelayMs = ms;
        if (mMediaPlayer != null) mMediaPlayer.setSpuDelay(subDelayMs * 1000L);
    }
    @Override public int getRatioMode() { return ratioMode; }
    @Override public float getZoomScale() { return zoomScale; }
    @Override public void applyRatioAndZoom(int newRatioMode, float newZoomScale) {
        ratioMode = Math.max(0, Math.min(ASPECT_NAMES.length - 1, newRatioMode));
        zoomScale = Math.max(0.5f, Math.min(3.0f, newZoomScale));
        applyRatioMode();
    }
    @Override public String[] getAspectNames() { return ASPECT_NAMES; }
    @Override public void openExternalSubtitlePicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, 202);
    }
    @Override public void openAudioEffectDialog() { showAudioEffectDialog(); }

    // --- PlayerOverlayHelper.Host implementation ---
    @Override public void onOverlayDrawerOpened() {
        handler.removeCallbacks(hideRun);
        collapseQuickTools(false);
        if (controlsOverlay != null) {
            controlsOverlay.animate().cancel();
            controlsOverlay.setAlpha(1f);
            controlsOverlay.setVisibility(View.GONE);
        }
        hideStartOverPill(false);
        updateSubtitleHudClearanceForState(false, false);
        hideSystemUI();
    }
    @Override public void onOverlayDrawerClosed() {
        hideControlsImmediately();
    }
    @Override public void onSpeedClicked() { showSpeedDialog(); }
    @Override public void onBgPlayClicked() {
        isBgPlay = !isBgPlay;
        updateBgPlayTint();
        showHud(isBgPlay ? "Background Play: ON" : "Background Play: OFF");
        scheduleHide();
    }
    @Override public void onMuteClicked() {
        isMuted = !isMuted;
        applyMuteState();
        showHud(isMuted ? "Muted" : "Unmuted");
        scheduleHide();
    }
    @Override public void onRotateClicked() { toggleOrientation(); scheduleHide(); }
    @Override public void onScreenshotClicked() { scheduleHide(); takeScreenshot(); }
    @Override public void onNightModeClicked() {
        isNightMode = !isNightMode;
        nightOverlay.setVisibility(isNightMode ? View.VISIBLE : View.GONE);
        refreshQuickTools();
        showHud(isNightMode ? "Night Mode: ON" : "Night Mode: OFF");
        scheduleHide();
    }
    @Override public void onMirrorClicked() {
        isMirrored = !isMirrored;
        applyVideoTransform();
        refreshQuickTools();
        showHud(isMirrored ? "Mirror Flip: ON" : "Mirror Flip: OFF");
        scheduleHide();
    }
    @Override public void onQueueClicked() { showQueueDialog(); }
    @Override public void onShareClicked() {
        VideoItem item = getCurrentItem();
        if (item == null || item.path == null || item.isVaultItem) {
            showHud("Cannot share this item");
            return;
        }
        try {
            Uri uri = item.path.startsWith("content://")
                    ? Uri.parse(item.path)
                    : FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", new File(item.path));
            Intent sh = new Intent(Intent.ACTION_SEND);
            sh.setType("video/*");
            sh.putExtra(Intent.EXTRA_STREAM, uri);
            sh.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(sh, "Share Video"));
        } catch (Exception e) {
            showHud("Unable to share video");
        }
    }
    @Override public void onAddToPlaylistClicked() {
        VideoItem item = getCurrentItem();
        if (item == null || item.path == null) return;
        final int token = beginModal();
        ArrayList<VideoItem> single = new ArrayList<>();
        single.add(item);
        ArrayList<String> existing = prefs.getPlaylistNames();
        if (!existing.isEmpty()) {
            String[] opts = new String[existing.size() + 1];
            for (int i = 0; i < existing.size(); i++) opts[i] = existing.get(i);
            opts[existing.size()] = "+ Create new playlist";
            AlertDialog dlg = UiHelper.showDialog(UiHelper.dialogBuilder(this)
                    .setTitle("Add to Playlist")
                    .setItems(opts, (d, w) -> {
                        if (w < existing.size()) {
                            prefs.addToPlaylist(existing.get(w), single);
                            showHud("Added to " + existing.get(w));
                        } else {
                            promptNewPlaylistForCurrent(single);
                        }
                    }));
            dlg.setOnDismissListener(d -> endModal(token));
        } else {
            endModal(token);
            promptNewPlaylistForCurrent(single);
        }
    }
    private void promptNewPlaylistForCurrent(ArrayList<VideoItem> single) {
        final int token = beginModal();
        android.widget.EditText et = UiHelper.styledInput(this, "Playlist name", null);
        AlertDialog dlg = UiHelper.showDialog(UiHelper.dialogBuilder(this)
                .setTitle("New Playlist")
                .setView(UiHelper.wrapDialogInput(this, et))
                .setPositiveButton("Add", (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (!n.isEmpty()) {
                        prefs.addToPlaylist(n, single);
                        showHud("Added to " + n);
                    }
                })
                .setNegativeButton("Cancel", null));
        dlg.setOnDismissListener(d -> endModal(token));
    }
    @Override public void onToggleFavouriteClicked() {
        VideoItem item = getCurrentItem();
        if (item == null || item.path == null) return;
        prefs.toggleFavorite(item.path);
        boolean fav = prefs.isFavorite(item.path);
        showHud(fav ? "Added to Favourites" : "Removed from Favourites");
    }
    @Override public void onRefreshQuickTools() { refreshQuickTools(); }
    @Override public boolean isBgPlayActive() { return isBgPlay; }
    @Override public boolean isMutedActive() { return isMuted; }
    @Override public boolean isNightModeActive() { return isNightMode; }
    @Override public boolean isMirroredActive() { return isMirrored; }
    @Override public int getActiveDecoderMode() { return activeDecoder > 0 ? activeDecoder : decoderMode; }
    @Override public void onDecoderSelected(int mode, boolean fileOnly) {
        applyDecoderMode(mode, fileOnly);
    }
    @Override public boolean isVideoDisplayEnabled() { return videoDisplayEnabled; }
    @Override public void setVideoDisplayEnabled(boolean enabled) {
        videoDisplayEnabled = enabled;
        if (mVideoLayout != null) mVideoLayout.setVisibility(enabled ? View.VISIBLE : View.INVISIBLE);
        showHud(enabled ? "Video Display: ON" : "Video Display: OFF (Audio Only)");
    }
    @Override public boolean areShortcutsEnabled() { return shortcutsEnabled; }
    @Override public void setShortcutsEnabled(boolean enabled) {
        shortcutsEnabled = enabled;
        if (quickToolsContainer != null) quickToolsContainer.setVisibility(enabled ? View.VISIBLE : View.GONE);
        showHud(enabled ? "Shortcuts: ON" : "Shortcuts: OFF");
    }
    @Override public float getCurrentSpeed() { return currentSpeed; }
    @Override public int getVolumeBoost() { return volumeBoost; }
    @Override public void setVolumeBoost(int boost) {
        volumeBoost = boost;
        prefs.setDefaultVolumeBoost(boost);
        isMuted = false;
        applyMuteState();
    }
    @Override public void onToggleSwAudioDecoder(boolean enabled) {
        prefs.setSwAudioDecoder(enabled);
        rebuildLibVlcAndResume(enabled ? "SW Audio Decoder: ON" : "SW Audio Decoder: OFF");
    }
    @Override public void onToggleStereoMono() {
        boolean next = !prefs.isStereoMono();
        prefs.raw().edit().putBoolean("mono_audio", next).apply();
        rebuildLibVlcAndResume(next ? "Stereo Mode: Mono" : "Stereo Mode: Stereo");
    }
    @Override public void openExternalAudioPicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        startActivityForResult(i, 203);
    }
    @Override public @Nullable String getExternalSubtitleName() { return externalSubtitleName; }
    @Override public boolean isUsingExternalSubtitle() { return usingExternalSubtitle; }
    @Override public void selectExternalSubtitle() {
        usingExternalSubtitle = true;
        if (mMediaPlayer != null) {
            try { mMediaPlayer.setSpuTrack(-1); } catch (Exception ignored) {}
        }
    }
    @Override public void selectEmbeddedSubtitleTrack(int trackId, String trackName) {
        usingExternalSubtitle = false;
        if (subtitleOverlay != null) subtitleOverlay.setSubtitleText("");
        if (mMediaPlayer != null) {
            try { mMediaPlayer.setSpuTrack(trackId); } catch (Exception ignored) {}
        }
    }
    @Override public int getSubSpeedPercent() { return subSpeedPercent; }
    @Override public void setSubSpeedPercent(int pct) {
        subSpeedPercent = Math.max(50, Math.min(200, pct));
    }
    @Override public void resetSubtitlePosition() {
        if (subtitleOverlay != null) subtitleOverlay.resetPosition();
    }

    @Override
    public void onBackPressed() {
        if (PlayerOverlayHelper.isAnyOverlayOpen(this)) {
            PlayerOverlayHelper.dismissAllOverlays(this, this);
            return;
        }
        super.onBackPressed();
    }

    private void handleSurfacesRestoredFromBackground() {
        if (!leftToBackground) return;
        leftToBackground = false;
        boolean wantPlay = resumeAfterBackground;
        resumeAfterBackground = false;
        if (mMediaPlayer == null || isFinishing() || isDestroyed()) return;
        if (mVideoLayout != null && mVideoLayout.getWidth() > 0 && mVideoLayout.getHeight() > 0) {
            mMediaPlayer.getVLCVout().setWindowSize(mVideoLayout.getWidth(), mVideoLayout.getHeight());
        }
        if (PlaylistHolder.currentList == null || PlaylistHolder.currentIndex < 0
                || PlaylistHolder.currentIndex >= PlaylistHolder.currentList.size()) {
            return;
        }
        VideoItem item = PlaylistHolder.currentList.get(PlaylistHolder.currentIndex);
        String playPath = (item.isVaultItem && tempVaultFile != null && tempVaultFile.exists())
                ? tempVaultFile.getAbsolutePath() : item.path;
        if (playPath == null || playPath.isEmpty()) return;
        long targetPos = Math.max(0L, backgroundSavedPosMs);
        RestoreContext ctx = captureCurrentRestoreContext(
                targetPos, wantPlay, activeDecoder > 0 ? activeDecoder : -1);
        Boolean desiredPortrait = applyResolvedOrientation(item);
        startMediaInternal(playPath, item.path, item, currentProbe, ++playbackSeq, desiredPortrait,
                activeDecoder > 0 ? activeDecoder : null, lastPreloadedSubs, ctx);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mMediaPlayer != null && mVideoLayout != null) {
            if (!mMediaPlayer.getVLCVout().areViewsAttached()) {
                mMediaPlayer.attachViews(mVideoLayout, null, true, false);
                if (mVideoLayout.getWidth() > 0 && mVideoLayout.getHeight() > 0) {
                    mMediaPlayer.getVLCVout().setWindowSize(mVideoLayout.getWidth(), mVideoLayout.getHeight());
                }
            }
            if (leftToBackground && surfacesCreated) {
                handleSurfacesRestoredFromBackground();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyControlCustomizations();
        if (subtitleOverlay != null) subtitleOverlay.applyAppearance();
        if (isMuted) applyMuteState();
        if (!leftToBackground && resumeAfterBackground) {
            resumeAfterBackground = false;
            if (mMediaPlayer != null && hasStartedPlayback) {
                resumePlayback();
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(pendingPausedFramePauseRun);
        pendingPausedFrameRefresh = false;
        saveCurrentPos();
        boolean pip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
        if (!isBgPlay && !pip && !isChangingConfigurations()) {
            boolean wasPlaying = mMediaPlayer != null && (!isPausedByUser || mMediaPlayer.isPlaying());
            if (!leftToBackground) {
                resumeAfterBackground = wasPlaying;
            }
            if (mMediaPlayer != null) {
                backgroundSavedPosMs = seekCoordinator.getAnchorTime(mMediaPlayer.getTime(), SystemClock.elapsedRealtime());
                if (wasPlaying || mMediaPlayer.isPlaying()) {
                    pausePlayback();
                }
            }
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        boolean pip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
        if (!isBgPlay && !pip && !isChangingConfigurations() && mMediaPlayer != null) {
            leftToBackground = true;
            surfacesCreated = false;
            if (mMediaPlayer.getVLCVout().areViewsAttached()) {
                mMediaPlayer.detachViews();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        playbackSeq++;
        pausePlaySeq++;
        seekAudioToken++;
        isVolumeRamping = false;
        pendingPausedFrameRefresh = false;
        pendingPlayStartRun = null;
        volumeRampHandler.removeCallbacksAndMessages(null);
        seekVolumeHandler.removeCallbacksAndMessages(null);
        handler.removeCallbacksAndMessages(null);
        playerBgExec.shutdownNow();
        if (noisyReceiverRegistered) {
            try { unregisterReceiver(noisyReceiver); } catch (Exception ignored) {}
            noisyReceiverRegistered = false;
        }
        if (mediaSession != null) {
            try { mediaSession.setActive(false); mediaSession.release(); } catch (Exception ignored) {}
            mediaSession = null;
        }
        saveCurrentPos();
        if (focusListener != null) {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) am.abandonAudioFocus(focusListener);
            hasAudioFocus = false;
        }
        if (mMediaPlayer != null) {
            mMediaPlayer.setVolume(0);
            mMediaPlayer.stop();
            mMediaPlayer.getVLCVout().removeCallback(vlcVoutCallback);
            if (mMediaPlayer.getVLCVout().areViewsAttached()) {
                mMediaPlayer.detachViews();
            }
            mMediaPlayer.release();
            mMediaPlayer = null;
        }
        if (mCurrentMedia != null) {
            try { mCurrentMedia.release(); } catch (Exception ignored) {}
            mCurrentMedia = null;
        }
        if (mLibVLC != null) { mLibVLC.release(); mLibVLC = null; }
        cleanupVaultPlay();
        if (tempSubFile != null && tempSubFile.exists()) tempSubFile.delete();
        if (tempAudioFile != null && tempAudioFile.exists()) tempAudioFile.delete();
        if (tempIntentVideoFile != null && tempIntentVideoFile.exists()) tempIntentVideoFile.delete();
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}
