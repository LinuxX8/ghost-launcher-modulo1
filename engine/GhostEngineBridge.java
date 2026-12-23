package net.kdt.pojavlaunch.ghost;

import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;

import com.ghost.launcher.GhostEngine;
import com.ghost.launcher.GhostProgress;
import com.ghost.launcher.GhostUi;
import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.LauncherActivity;
import net.kdt.pojavlaunch.PojavProfile;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.extra.ExtraConstants;
import net.kdt.pojavlaunch.extra.ExtraCore;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.progresskeeper.ProgressKeeper;
import net.kdt.pojavlaunch.value.MinecraftAccount;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;

/**
 * Puente entre la interfaz Ghost (módulo ghostui) y el motor de Amethyst (LGPLv3).
 * Traduce las órdenes de Ghost a las estructuras del motor: cuenta, perfil de lanzamiento, RAM y arranque.
 */
public class GhostEngineBridge implements GhostEngine {
    private static final String[] PROGRESS_KEYS = {
            ProgressLayout.DOWNLOAD_MINECRAFT, ProgressLayout.UNPACK_RUNTIME,
            ProgressLayout.INSTALL_MODPACK, ProgressLayout.AUTHENTICATE_MICROSOFT,
            ProgressLayout.DOWNLOAD_VERSION_LIST
    };

    private final LauncherActivity mActivity;
    private boolean mProgressHooked = false;

    public GhostEngineBridge(LauncherActivity activity) {
        mActivity = activity;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public File gameDir() {
        return new File(Tools.DIR_GAME_NEW);
    }

    @Override
    public void setProgressListener(final GhostProgress listener) {
        if (listener == null || mProgressHooked) return;
        mProgressHooked = true;
        for (final String key : PROGRESS_KEYS) {
            ProgressKeeper.addListener(key, new net.kdt.pojavlaunch.progresskeeper.ProgressListener() {
                @Override
                public void onProgressStarted() {
                    listener.onProgress("Preparando…", -1);
                }

                @Override
                public void onProgressUpdated(int progress, int resid, Object... va) {
                    String text;
                    try {
                        text = resid != -1 ? mActivity.getString(resid, va) : (va != null && va.length > 0 ? String.valueOf(va[0]) : "");
                    } catch (Exception e) {
                        text = "Trabajando…";
                    }
                    listener.onProgress(text, progress);
                }

                @Override
                public void onProgressEnded() {
                    listener.onProgress(null, -1);
                }
            });
        }
    }

    @Override
    public String launch(final String profileKey, final String profileName, final String versionId,
                         final String jvmArgs, final int ramMb, final File instanceDir,
                         final String accountName, final String accountUuid, final String mcToken,
                         final String refreshToken, final long expiresAtMs, final boolean isLocal) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mActivity.runOnUiThread(() -> launch(profileKey, profileName, versionId, jvmArgs, ramMb, instanceDir,
                    accountName, accountUuid, mcToken, refreshToken, expiresAtMs, isLocal));
            return null;
        }
        try {
            // 1) Cuenta: se guarda con el formato del motor y se selecciona
            MinecraftAccount acc = new MinecraftAccount();
            acc.username = accountName;
            acc.profileId = accountUuid;
            if (isLocal) {
                // Perfil local: el motor lo reconoce por el marcador "0" (sin sesión); no hay token real.
                acc.accessToken = "0";
                acc.isMicrosoft = false;
                acc.msaRefreshToken = "0";
                acc.expiresAt = 0;
            } else {
                acc.accessToken = mcToken;
                acc.isMicrosoft = true;
                acc.msaRefreshToken = refreshToken;
                acc.expiresAt = expiresAtMs;
            }
            acc.save();
            PojavProfile.setCurrentProfile(mActivity, accountName);
            mActivity.getGhostAccountSpinner().reloadAccounts(true, 0);

            // 2) Perfil de lanzamiento del motor, con su propia carpeta de juego (mods, mundos, opciones)
            LauncherProfiles.load();
            MinecraftProfile p = LauncherProfiles.mainProfileJson.profiles.get(profileKey);
            if (p == null) p = MinecraftProfile.createTemplate();
            p.name = profileName;
            p.lastVersionId = versionId;
            p.javaArgs = cleanJvmArgs(jvmArgs);
            String home = Tools.DIR_GAME_HOME;
            String abs = instanceDir.getAbsolutePath();
            p.gameDir = abs.startsWith(home + "/") ? abs.substring(home.length() + 1) : abs;
            LauncherProfiles.mainProfileJson.profiles.put(profileKey, p);
            LauncherProfiles.write();
            LauncherPreferences.DEFAULT_PREF.edit()
                    .putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, profileKey)
                    .putInt("allocation", ramMb)
                    .apply();
            LauncherPreferences.PREF_RAM_ALLOCATION = ramMb;

            // 3) El motor valida, descarga lo que falte (Java, librerías, recursos) y arranca el juego
            ExtraCore.setValue(ExtraConstants.LAUNCH_GAME, true);
            return null;
        } catch (Throwable t) {
            return "El motor no pudo preparar el lanzamiento: " + t.getMessage();
        }
    }

    /** La RAM la fija el motor con su ajuste global; se quitan -Xmx/-Xms para no duplicarla. */
    private static String cleanJvmArgs(String args) {
        if (args == null) return null;
        StringBuilder sb = new StringBuilder();
        for (String a : args.trim().split("\\s+")) {
            if (a.isEmpty() || a.startsWith("-Xmx") || a.startsWith("-Xms")) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(a);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    @Override
    public void openClassic() {
        GhostUi.setVisible(false);
        Button back = new Button(mActivity);
        back.setText("👻 Ghost");
        back.setOnClickListener(v -> {
            ((ViewGroup) v.getParent()).removeView(v);
            GhostUi.setVisible(true);
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END);
        lp.setMargins(0, 0, 32, 32);
        mActivity.addContentView(back, lp);
    }
}
