package com.example.pccursor;

import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import java.io.InputStream;

/** Runs inside the Shizuku process (shell or root uid). */
public class CursorService extends ICursorService.Stub {
    private static final String OWNER = "com.android.shell";

    @Override
    public String apply(String name, String resource, ParcelFileDescriptor png, String config) {
        try {
            Class<?> frro = Class.forName("android.content.om.FabricatedOverlay");
            Class<?> builder = Class.forName("android.content.om.FabricatedOverlay$Builder");
            Object b = builder.getConstructor(String.class, String.class, String.class)
                    .newInstance(OWNER, name, "android");
            Object overlay = builder.getMethod("build").invoke(b);
            frro.getMethod("setResourceValue", String.class, ParcelFileDescriptor.class, String.class)
                    .invoke(overlay, resource, png, config);

            Class<?> tx = Class.forName("android.content.om.OverlayManagerTransaction");
            Object t = tx.getMethod("newInstance").invoke(null);
            tx.getMethod("registerFabricatedOverlay", frro).invoke(t, overlay);

            IBinder binder = (IBinder) Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class).invoke(null, "overlay");
            Object om = Class.forName("android.content.om.IOverlayManager$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, binder);
            Class.forName("android.content.om.IOverlayManager").getMethod("commit", tx).invoke(om, t);
            return run("enable", name);
        } catch (Throwable e) {
            Throwable c = e.getCause() != null ? e.getCause() : e;
            return "Ошибка: " + c;
        }
    }

    @Override
    public String disable(String name) {
        return run("disable", name);
    }

    private String run(String action, String name) {
        try {
            Process p = new ProcessBuilder("cmd", "overlay", action, "--user", "current",
                    OWNER + ":" + name).redirectErrorStream(true).start();
            try (InputStream in = p.getInputStream()) {
                String out = new String(in.readAllBytes()).trim();
                int code = p.waitFor();
                return action + ": код " + code + (out.isEmpty() ? "" : ", " + out);
            }
        } catch (Exception e) {
            return "Ошибка: " + e;
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }
}
