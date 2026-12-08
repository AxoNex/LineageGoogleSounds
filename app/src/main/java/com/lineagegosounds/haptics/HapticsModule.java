package com.lineagegosounds.haptics;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * Enables the Android 17 per-ringtone haptics pipeline on LineageOS 24 for
 * incoming calls, and redirects Settings' ringtone picker to Google Sounds.
 *
 * <p>Alarm-specific behaviour is intentionally not modified: the AOSP desk
 * clock keeps its stock fixed vibration.</p>
 */
public final class HapticsModule extends XposedModule {

    private static final String TAG = "LineageGSPHaptics";
    private static final String ACTION_PICK = "android.intent.action.RINGTONE_PICKER";
    private static final String GOOGLE_SOUNDS = "com.google.android.soundpicker";
    private static final String VIBRATION_PARAM = "vibration_uri";

    private static volatile boolean sGoogleSoundsInstalled;

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        log(Log.INFO, TAG, "loaded in " + param.getProcessName()
                + " (systemServer=" + param.isSystemServer() + ")");
    }

    @Override
    public void onSystemServerStarting(XposedModuleInterface.SystemServerStartingParam param) {
        ClassLoader cl = param.getClassLoader();
        hookHapticsFlags(cl);
        hookVibrationSupport(cl);
        hookTelecomRinger(cl);
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        String pkg = param.getPackageName();
        ClassLoader cl = param.getClassLoader();
        if ("com.android.settings".equals(pkg)) {
            hookSettingsPicker(cl);
        } else if ("com.android.server.telecom".equals(pkg)) {
            hookHapticsFlags(cl);
            hookVibrationSupport(cl);
            hookTelecomRinger(cl);
        }
    }

    private void hookHapticsFlags(ClassLoader cl) {
        String[] names = {
                "com.android.internal.hidden_from_bootclasspath.android.media.audio.Flags",
                "android.media.audio.Flags"
        };
        for (String name : names) {
            try {
                Class<?> flags = Class.forName(name, false, cl);
                Method method = flags.getDeclaredMethod("enableRingtoneHapticsCustomization");
                if (method.getReturnType() != boolean.class) {
                    continue;
                }
                hook(method).intercept(chain -> true);
                log(Log.INFO, TAG, "hooked haptics flag: " + name);
                return;
            } catch (Throwable t) {
                log(Log.DEBUG, TAG, "flag class unavailable: " + name + " (" + t + ")");
            }
        }
    }

    private void hookVibrationSupport(ClassLoader cl) {
        try {
            Class<?> utils = Class.forName("android.media.Utils", false, cl);
            Method method = utils.getDeclaredMethod(
                    "isRingtoneVibrationSettingsSupported", Context.class);
            hook(method).intercept(chain -> true);
            log(Log.INFO, TAG, "hooked Utils.isRingtoneVibrationSettingsSupported");
        } catch (Throwable t) {
            log(Log.WARN, TAG, "cannot hook vibration support: " + t);
        }
    }

    private void hookTelecomRinger(ClassLoader cl) {
        try {
            Class<?> ringer = Class.forName("com.android.server.telecom.Ringer", false, cl);
            for (Constructor<?> constructor : ringer.getDeclaredConstructors()) {
                hook(constructor).intercept(chain -> {
                    Object result = chain.proceed();
                    Object self = chain.getThisObject();
                    if (self != null) {
                        setBooleanField(self, "mRingtoneVibrationSupported", true);
                    }
                    return result;
                });
            }
            log(Log.INFO, TAG, "hooked Telecom Ringer constructors");

            try {
                Class<?> call = Class.forName("android.telecom.Call", false, cl);
                Method useCustom = ringer.getDeclaredMethod("useCustomVibration", call);
                hook(useCustom).intercept(chain -> {
                    Uri uri = ringtoneOfCall(chain.getArg(0));
                    if (uri != null && uri.getQueryParameter(VIBRATION_PARAM) != null) {
                        return true;
                    }
                    return chain.proceed();
                });
            } catch (Throwable t) {
                log(Log.DEBUG, TAG, "useCustomVibration hook skipped: " + t);
            }
        } catch (Throwable t) {
            log(Log.DEBUG, TAG, "Telecom Ringer not in this process: " + t);
        }
    }

    private void hookSettingsPicker(ClassLoader cl) {
        try {
            Class<?> preference = Class.forName(
                    "com.android.settings.RingtonePreference", false, cl);
            for (Constructor<?> constructor : preference.getDeclaredConstructors()) {
                hook(constructor).intercept(chain -> {
                    Object result = chain.proceed();
                    Object self = chain.getThisObject();
                    if (self != null) {
                        Context context = (Context) invokeNoArg(self, "getContext");
                        if (context != null) {
                            sGoogleSoundsInstalled = isInstalled(context, GOOGLE_SOUNDS);
                        }
                        Intent intent = (Intent) invokeNoArg(self, "getIntent");
                        if (intent != null && ACTION_PICK.equals(intent.getAction())
                                && sGoogleSoundsInstalled) {
                            intent.setPackage(GOOGLE_SOUNDS);
                        }
                    }
                    return result;
                });
            }
            log(Log.INFO, TAG, "hooked Settings RingtonePreference");
        } catch (Throwable t) {
            log(Log.WARN, TAG, "cannot hook Settings picker: " + t);
        }
    }

    private static Uri ringtoneOfCall(Object call) {
        if (call == null) {
            return null;
        }
        try {
            Object ringtone = call.getClass().getMethod("getRingtone").invoke(call);
            return ringtone instanceof Uri ? (Uri) ringtone : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isInstalled(Context context, String pkg) {
        try {
            context.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object invokeNoArg(Object target, String methodName) {
        try {
            Method method = target.getClass().getMethod(methodName);
            return method.invoke(target);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void setBooleanField(Object target, String name, boolean value) {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                field.setBoolean(target, value);
                return;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }
}
