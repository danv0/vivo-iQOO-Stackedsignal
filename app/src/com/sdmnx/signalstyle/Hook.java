package com.sdmnx.signalstyle;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class Hook implements IXposedHookLoadPackage {

    private static final String PKG = "com.android.systemui";
    private static final String TARGET = "com.vivo.systemui.statusbar.network.VivoMobileSignal";



    private static int ID_SIGNAL;
    private static int ID_TYPE;
    private static int ID_IN;
    private static int ID_OUT;
    private static int ID_INOUT;
    private static int ID_HD;

    private static final Map<View, Integer> LEVELS = new IdentityHashMap<>();

    private static final Map<View, Boolean> COMBINE = new java.util.WeakHashMap<>();
    private static final Map<View, int[]> ORIG_LP = new IdentityHashMap<>();


    private static int DOTS_LEVEL = -1;
    private static int lastPl = -99, lastSl = -99;

    private static Hook sInstance;
    private static java.lang.ref.WeakReference<ViewGroup> sContainer =
            new java.lang.ref.WeakReference<>(null);


    static void requestRefresh() {
        Hook h = sInstance;
        if (h != null) {
            synchronized (LEVELS) {
                h.refresh();
            }
        }
        syncNow();
    }


    static void syncNow() {
        ViewGroup c = sContainer.get();
        if (c == null) return;
        try {
            sync5g(c);
            dumpMobile(c);
            c.requestLayout();
        } catch (Throwable ignored) { }
    }


    private static void dumpMobile(ViewGroup container) {
        for (int i = 0; i < container.getChildCount(); i++) {
            View c = container.getChildAt(i);
            if (!c.getClass().getName().contains("ModernStatusBarMobileView")) continue;
            dumpView(c, 1);
        }
    }

    private static void dumpView(View v, int depth) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) sb.append(' ');
        sb.append(v.getClass().getSimpleName())
          .append(" id=").append(Integer.toHexString(v.getId()))
          .append(" vis=").append(v.getVisibility())
          .append(" a=").append(v.getAlpha())
          .append(" w=").append(v.getWidth());
        android.util.Log.i("SignalStyle", sb.toString());
        if (v instanceof ViewGroup && depth < 6) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) dumpView(g.getChildAt(i), depth + 1);
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !PKG.equals(lpparam.packageName)) return;
        sInstance = this;
        hookLevel(lpparam);
        hookMargin(lpparam);
        hookMobileArt(lpparam);
    }


    private final XC_MethodHook levelHook = new XC_MethodHook() {
        @Override
        protected void afterHookedMethod(MethodHookParam param) {
            try {
                onLevel(param);
            } catch (Throwable t) {
                XposedBridge.log("[SignalStyle] apply failed: " + t);
            }
        }
    };



    private void hookLevel(XC_LoadPackage.LoadPackageParam lpparam) {
        Class<?> cls;
        try {
            cls = XposedHelpers.findClass(TARGET, lpparam.classLoader);
        } catch (Throwable t) {
            XposedBridge.log("[SignalStyle] class not found: " + TARGET + " / " + t);
            return;
        }
        int hooked = 0;
        for (java.lang.reflect.Method m : cls.getDeclaredMethods()) {
            if (!"setLevel".equals(m.getName())) continue;
            if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
            Class<?>[] p = m.getParameterTypes();
            if (p.length < 1 || p[0] != int.class) continue;
            try {
                XposedBridge.hookMethod(m, levelHook);
                hooked++;
                XposedBridge.log("[SignalStyle] hooked setLevel" + java.util.Arrays.toString(p));
            } catch (Throwable t) {
                XposedBridge.log("[SignalStyle] hook setLevel" + java.util.Arrays.toString(p)
                        + " failed: " + t);
            }
        }
        if (hooked == 0) XposedBridge.log("[SignalStyle] WARN: no setLevel found in " + TARGET);
        else XposedBridge.log("[SignalStyle] config keep5g=" + Config.keep5g()
                + " arrows=" + Config.nativeArrows());
    }



    private void hookMobileArt(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(android.widget.ImageView.class, "setImageResource",
                    int.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                ImageView iv = (ImageView) param.thisObject;
                                int resId = (Integer) param.args[0];
                                if (iv.getClass().getName().contains("VivoMobileSignal")) return;
                                if (findAncestor(iv, "ModernStatusBarMobileView", 6) == null) return;
                                Drawable def = defaultDrawable(iv.getContext(), resId, false);
                                if (def != null) iv.setImageDrawable(def);
                                Hook.requestRefresh();
                            } catch (Throwable ignored) { }
                        }
                    });
            XposedBridge.log("[SignalStyle] hooked ImageView#setImageResource (default art)");
        } catch (Throwable t) {
            XposedBridge.log("[SignalStyle] art hook failed: " + t);
        }
    }

    private static java.lang.ref.WeakReference<android.content.res.Resources> sBaseRes =
            new java.lang.ref.WeakReference<>(null);


    private static Drawable defaultDrawable(android.content.Context ctx, int resId) {
        return defaultDrawable(ctx, resId, false);
    }


    private static android.content.res.Resources buildBaseResources(android.content.Context ctx) {
        String[] paths;
        try {
            paths = new String[]{
                    ctx.getPackageCodePath(),
                    "/system/priv-app/SystemUI/SystemUI.apk",
                    "/system_ext/priv-app/SystemUI/SystemUI.apk",
                    "/product/priv-app/SystemUI/SystemUI.apk"
            };
        } catch (Throwable t) {
            paths = new String[]{"/system/priv-app/SystemUI/SystemUI.apk"};
        }
        for (String p : paths) {
            if (p == null) continue;
            try {
                Class<?> amClass = Class.forName("android.content.res.AssetManager");
                Object am = amClass.getDeclaredConstructor().newInstance();
                java.lang.reflect.Method add = amClass.getDeclaredMethod("addAssetPath", String.class);
                add.setAccessible(true);
                Object ret = add.invoke(am, p);
                if (ret instanceof Integer && ((Integer) ret) == 0) continue;
                android.content.res.Resources r = new android.content.res.Resources(
                        (android.content.res.AssetManager) am,
                        ctx.getResources().getDisplayMetrics(),
                        ctx.getResources().getConfiguration());
                XposedBridge.log("[SignalStyle] base resources from " + p);
                return r;
            } catch (Throwable ignored) { }
        }
        return null;
    }

    private static Drawable defaultDrawable(android.content.Context ctx, int resId, boolean plainCombine) {
        try {
            android.content.res.Resources base = sBaseRes.get();
            if (base == null) {
                base = buildBaseResources(ctx);
                if (base == null) return null;
                sBaseRes = new java.lang.ref.WeakReference<>(base);
            }
            int id = resId;
            if (plainCombine) {


                try {
                    String name = ctx.getResources().getResourceEntryName(resId);
                    if (name != null && name.endsWith("_combine")) {
                        int plain = base.getIdentifier(
                                name.substring(0, name.length() - "_combine".length()),
                                "drawable", "com.android.systemui");
                        if (plain != 0) id = plain;
                    }
                } catch (Throwable ignored) { }
            }
            return base.getDrawable(id, null);
        } catch (Throwable t) {
            return null;
        }
    }



    private void hookMargin(XC_LoadPackage.LoadPackageParam lpparam) {
        boolean ok = false;
        try {
            XposedHelpers.findAndHookMethod(
                    "com.android.systemui.statusbar.phone.StatusIconContainer",
                    lpparam.classLoader, "calculateIconTranslations",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                applyMargin((ViewGroup) param.thisObject);
                            } catch (Throwable t) {
                                XposedBridge.log("[SignalStyle] margin failed: " + t);
                            }
                        }
                    });
            ok = true;
            XposedBridge.log("[SignalStyle] hooked calculateIconTranslations (margin)");
        } catch (Throwable t) {
            XposedBridge.log("[SignalStyle] margin hook failed: " + t);
        }

        if (!ok) {
            try {
                XposedHelpers.findAndHookMethod(
                        "com.android.systemui.statusbar.phone.StatusIconContainer",
                        lpparam.classLoader, "onLayout",
                        boolean.class, int.class, int.class, int.class, int.class,
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    applyMargin((ViewGroup) param.thisObject);
                                } catch (Throwable t) {
                                    XposedBridge.log("[SignalStyle] margin(onLayout) failed: " + t);
                                }
                            }
                        });
                XposedBridge.log("[SignalStyle] hooked onLayout fallback (margin)");
            } catch (Throwable t) {
                XposedBridge.log("[SignalStyle] onLayout fallback failed: " + t);
            }
        }
    }

    private static boolean sRestartReceiver;


    private static void ensureRestartReceiver(android.content.Context ctx) {
        if (sRestartReceiver) return;
        sRestartReceiver = true;
        try {
            android.content.IntentFilter f = new android.content.IntentFilter(
                    "com.sdmnx.signalstyle.RESTART_SUI");
            ctx.registerReceiver(new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(android.content.Context c, android.content.Intent intent) {
                    android.os.Process.killProcess(android.os.Process.myPid());
                }
            }, f, android.content.Context.RECEIVER_EXPORTED);
            XposedBridge.log("[SignalStyle] restart receiver registered");
        } catch (Throwable t) {
            XposedBridge.log("[SignalStyle] restart receiver failed: " + t);
        }
    }


    private static final Map<android.content.res.Resources, int[]> ID_CACHE =
            new java.util.WeakHashMap<>();

    private static void ensureIds(android.content.res.Resources res) {
        if (res == null) return;
        int[] ids = ID_CACHE.get(res);
        if (ids == null) {
            ids = new int[]{
                    rid(res, "mobile_signal"),
                    rid(res, "mobile_type"),
                    rid(res, "mobile_in"),
                    rid(res, "mobile_out"),
                    rid(res, "inout_container"),
                    rid(res, "vivo_mobile_hd")
            };
            ID_CACHE.put(res, ids);
            XposedBridge.log("[SignalStyle] ids signal=0x" + Integer.toHexString(ids[0])
                    + " type=0x" + Integer.toHexString(ids[1])
                    + " in=0x" + Integer.toHexString(ids[2])
                    + " out=0x" + Integer.toHexString(ids[3])
                    + " inout=0x" + Integer.toHexString(ids[4])
                    + " hd=0x" + Integer.toHexString(ids[5]));
        }
        ID_SIGNAL = ids[0];
        ID_TYPE   = ids[1];
        ID_IN     = ids[2];
        ID_OUT    = ids[3];
        ID_INOUT  = ids[4];
        ID_HD     = ids[5];
    }

    private static int rid(android.content.res.Resources res, String name) {
        try {
            int id = res.getIdentifier(name, "id", PKG);
            if (id != 0) return id;
        } catch (Throwable ignored) { }
        return 0;
    }

    private static java.lang.ref.WeakReference<ViewGroup> sLoggedContainer =
            new java.lang.ref.WeakReference<>(null);


    private static void logTreeOnce(ViewGroup container) {
        if (sLoggedContainer.get() == container) return;
        sLoggedContainer = new java.lang.ref.WeakReference<>(container);
        try {
            int mobiles = 0, withSignal = 0;
            for (int i = 0; i < container.getChildCount(); i++) {
                View c = container.getChildAt(i);
                if (!c.getClass().getName().contains("ModernStatusBarMobileView")) continue;
                mobiles++;
                if (findViewById((ViewGroup) c, ID_SIGNAL) != null) withSignal++;
            }
            XposedBridge.log("[SignalStyle] container=" + container.getClass().getName()
                    + " children=" + container.getChildCount()
                    + " mobileViews=" + mobiles + " withSignal=" + withSignal);
        } catch (Throwable ignored) { }
    }

    private static void applyMargin(ViewGroup container) {
        Config.init(container.getContext(), container);
        ensureIds(container.getResources());
        sContainer = new java.lang.ref.WeakReference<>(container);
        ensureRestartReceiver(container.getContext());
        logTreeOnce(container);
        sync5g(container);








        int autoPx = 0;
        try {
            final int spId = container.getResources().getIdentifier(
                    "vivo_status_icons_space_os5_0", "dimen", PKG);
            final int sp = spId != 0
                    ? container.getResources().getDimensionPixelSize(spId) : 0;
            int visibleIdx = -1;
            for (int i = 0; i < container.getChildCount(); i++) {
                View c = container.getChildAt(i);
                if (c.getClass().getName().contains("ModernStatusBarMobileView") && c.getWidth() > 0) {
                    visibleIdx = i;
                }
            }
            if (visibleIdx >= 0) {
                for (int i = visibleIdx + 1; i < container.getChildCount(); i++) {
                    View c = container.getChildAt(i);
                    if (c.getClass().getName().contains("ModernStatusBarMobileView") && c.getWidth() == 0) {
                        autoPx += sp;
                    }
                }
            }
        } catch (Throwable ignored) { }


        int mobileCombos = 0;
        for (int i = 0; i < container.getChildCount(); i++) {
            if (container.getChildAt(i).getClass().getName().contains("ModernStatusBarMobileView")) mobileCombos++;
        }
        boolean dualForShift = false;
        try {
            android.telephony.SubscriptionManager sm2 = (android.telephony.SubscriptionManager)
                    container.getContext().getSystemService(
                            android.content.Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            dualForShift = sm2 != null && sm2.getActiveSubscriptionInfoCount() >= 2;
        } catch (Throwable ignored) { }
        autoPx += dualForShift ? 2 : 4;

        final float px = (Config.marginDp() - 2)
                * container.getResources().getDisplayMetrics().density + autoPx;
        if (px == 0) return;
        final int tagId = container.getResources().getIdentifier(
                "status_bar_view_state_tag", "id", "com.android.systemui");
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (!child.getClass().getName().contains("ModernStatusBarMobileView")) continue;
            Object state = tagId != 0 ? child.getTag(tagId) : null;
            if (state != null) {
                float x = XposedHelpers.getFloatField(state, "mXTranslation");
                XposedHelpers.setFloatField(state, "mXTranslation", x + px);
            } else {
                child.setTranslationX(child.getTranslationX() + px);
            }
        }
    }



    private static void sync5g(ViewGroup container) {
        boolean wifi = false;
        for (int i = 0; i < container.getChildCount(); i++) {
            View c = container.getChildAt(i);
            if (c.getClass().getName().contains("Wifi")
                    && c.getVisibility() == View.VISIBLE && c.getAlpha() > 0f && c.getWidth() > 0) {
                wifi = true;
                break;
            }
        }
        int comboCount = 0;
        for (int i = 0; i < container.getChildCount(); i++) {
            if (container.getChildAt(i).getClass().getName().contains("ModernStatusBarMobileView")) comboCount++;
        }
        boolean dualSim = comboCount >= 2;
        try {
            android.telephony.SubscriptionManager sm = (android.telephony.SubscriptionManager)
                    container.getContext().getSystemService(
                            android.content.Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm != null) dualSim = sm.getActiveSubscriptionInfoCount() >= 2;
        } catch (Throwable ignored) { }
        final boolean dual = dualSim;
        for (int i = 0; i < container.getChildCount(); i++) {
            View c = container.getChildAt(i);
            if (!c.getClass().getName().contains("ModernStatusBarMobileView")) continue;
            View five = findViewById((ViewGroup) c, ID_TYPE);
            if (five != null) {
                boolean show = Config.keep5g() && !wifi;
                setViewVisible(five, show);
                if (show) align5g(container, (ViewGroup) c, five, dual);
            }
            syncArrows((ViewGroup) c, Config.nativeArrows());
        }
    }



    private static void align5g(ViewGroup container, ViewGroup combo, View five, boolean dual) {
        if (five.getWidth() <= 0) return;

        if (dual) {
            if (five.getScaleX() != 0.92f) {
                five.setPivotX(0f);
                five.setPivotY(0f);
                five.setScaleX(0.92f);
                five.setScaleY(0.92f);
            }
        } else {
            if (five.getScaleX() != 1f) {
                five.setScaleX(1f);
                five.setScaleY(1f);
            }
        }
        if (five.getTranslationX() != 0f) five.setTranslationX(0f);

        final int[] p = new int[2];
        final int[] q = new int[2];


        View battery = findBattery(container);
        if (battery != null) {
            five.getLocationOnScreen(p);
            battery.getLocationOnScreen(q);
            int dy = q[1] - p[1];
            if (Math.abs(dy) <= 4 && dy != 0) {
                five.setTranslationY(five.getTranslationY() + dy);
            }
        }


        View signal = findViewById(combo, ID_SIGNAL);
        if (signal != null && signal.getHeight() > 0) {
            signal.getLocationOnScreen(q);
            final int sigBottom = q[1] + signal.getHeight();
            for (int id : new int[]{ID_IN, ID_OUT}) {
                View arrow = findViewById(combo, id);
                if (arrow == null || arrow.getHeight() <= 0 || arrow.getAlpha() <= 0f) continue;
                arrow.getLocationOnScreen(p);
                final int dy2 = sigBottom - (p[1] + arrow.getHeight()) - 2;
                if (Math.abs(dy2) > 1) arrow.setTranslationY(arrow.getTranslationY() + dy2);
            }
        }
    }



    private static int[] arrowIds() {
        return new int[]{ID_IN, ID_OUT, ID_INOUT, ID_HD};
    }

    private static void syncArrows(ViewGroup combo, boolean show) {
        for (int id : arrowIds()) {
            if (id == 0) continue;
            View v = findViewById(combo, id);

            if (v != null && v.getAlpha() != (show ? 1f : 0f)) {
                v.setAlpha(show ? 1f : 0f);
            }
        }
    }

    private static void setViewVisible(View v, boolean show) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null) return;
        if (lp.width > 0 && !ORIG_LP.containsKey(v)) {
            ORIG_LP.put(v, new int[]{lp.width, lp.height});
        }
        final int[] orig = ORIG_LP.get(v);
        final int w;
        if (show) {

            w = (orig != null && orig[0] > 0) ? orig[0] : ViewGroup.LayoutParams.WRAP_CONTENT;
            if (orig == null || orig[0] <= 0) ORIG_LP.put(v, new int[]{ViewGroup.LayoutParams.WRAP_CONTENT, lp.height});
        } else {
            w = 0;
        }
        if (lp.width != w) {
            lp.width = w;
            v.setLayoutParams(lp);
        }
        final float a = show ? 1f : 0f;
        if (v.getAlpha() != a) v.setAlpha(a);
    }

    private void onLevel(XC_MethodHook.MethodHookParam param) {
        if (!(param.thisObject instanceof ImageView)) return;
        final ImageView view = (ImageView) param.thisObject;
        final int level = (Integer) param.args[0];
        synchronized (LEVELS) {
            LEVELS.put(view, level);
            refresh();
        }
    }

    private void refresh() {
        final Map<View, List<View>> groups = new IdentityHashMap<>();
        for (View v : new ArrayList<>(LEVELS.keySet())) {

            if (!v.isAttachedToWindow()) continue;
            if (findAncestor(v, "ModernStatusBarMobileView", 6) == null) continue;
            View bar = findBar(v);
            if (bar == null) continue;

            List<View> l = groups.get(bar);
            if (l == null) { l = new ArrayList<>(); groups.put(bar, l); }
            l.add(v);
        }
        if (groups.isEmpty()) return;
        for (List<View> g : groups.values()) handleGroup(g);
    }



    private static View findBar(View v) {
        View cur = v;
        for (int i = 0; i < 48 && cur != null; i++) {
            final String n = cur.getClass().getName();
            if (n.contains("PhoneStatusBarView") || n.contains("KeyguardStatusBarView")) return cur;
            if (n.contains("SplitQs") || n.contains("QsPanel") || n.contains("QuickSettings")) return null;
            ViewParent p = cur.getParent();
            if (!(p instanceof View)) break;
            cur = (View) p;
        }
        View root = v.getRootView();
        if (root != null && root.getClass().getName().contains("StatusBarWindowView")) return root;
        return null;
    }

    private void handleGroup(List<View> bar) {

        final int[] slotLevel = {-1, -1};
        final View[] slotView = {null, null};
        for (View v : bar) {
            final int s = slotOf(v);
            final Integer lv = LEVELS.get(v);
            if (s >= 0 && s < 2 && lv != null) {
                slotLevel[s] = lv;
                slotView[s] = v;
            }
        }

        if (slotLevel[0] < 0 && slotLevel[1] < 0) {
            final List<View> sorted = new ArrayList<>(bar);
            sorted.sort(new java.util.Comparator<View>() {
                @Override public int compare(View a, View b) { return Integer.compare(xOf(a), xOf(b)); }
            });
            for (int i = 0; i < sorted.size() && i < 2; i++) {
                slotLevel[i] = LEVELS.get(sorted.get(i));
                slotView[i] = sorted.get(i);
            }
        }



        View primary = null;
        final int dataSlot = dataSlot(bar.get(0));
        for (View v : bar) {
            if (slotOf(v) == dataSlot) { primary = v; break; }
        }
        if (primary == null) primary = slotView[0] != null ? slotView[0] : slotView[1];
        if (primary == null) primary = bar.get(0);

        int top = slotLevel[0];
        int bottom = slotLevel[1];
        if (top < 0 && bottom >= 0) { top = bottom; bottom = -1; }
        if (top < 0) top = 0;

        expand(findAncestor(primary, "ModernStatusBarMobileView", 6));
        for (View v : bar) {
            if (v == primary) continue;
            collapse(findAncestor(v, "ModernStatusBarMobileView", 6));
        }

        final View barView = findBar(primary);
        final boolean isBar = barView != null
                && barView.getClass().getName().contains("PhoneStatusBarView");


        if (top != lastPl || bottom != lastSl) {
            lastPl = top;
            lastSl = bottom;
            XposedBridge.log("[SignalStyle] draw top=" + top + " bottom=" + bottom
                    + " " + (isBar ? "statusbar" : "keyguard"));
        }
        draw(primary, top, bottom);
    }



    private static View findViewById(ViewGroup root, int id) {
        if (id == 0) return null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View ch = root.getChildAt(i);
            if (ch.getId() == id) return ch;
            if (ch instanceof ViewGroup) {
                View r = findViewById((ViewGroup) ch, id);
                if (r != null) return r;
            }
        }
        return null;
    }


    private static View findBattery(View from) {
        android.view.ViewParent p = from.getParent();
        int depth = 0;
        while (p instanceof View && depth++ < 5) {
            View g = (View) p;
            View b = findBatteryIn(g, 0);
            if (b != null) return b;
            p = g.getParent();
        }
        return null;
    }

    private static View findBatteryIn(View v, int depth) {
        if (depth > 4) return null;
        if (v.getClass().getName().contains("Battery") && v.getWidth() > 0) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View r = findBatteryIn(g.getChildAt(i), depth + 1);
                if (r != null) return r;
            }
        }
        return null;
    }


    private static int slotOf(View v) {
        try {
            View combo = findAncestor(v, "ModernStatusBarMobileView", 6);
            if (combo == null) return -1;
            final int subId = XposedHelpers.getIntField(combo, "subId");
            if (subId < 0) return -1;
            android.telephony.SubscriptionManager sm =
                    (android.telephony.SubscriptionManager) v.getContext()
                            .getSystemService(android.content.Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) return -1;
            android.telephony.SubscriptionInfo info = sm.getActiveSubscriptionInfo(subId);
            return info == null ? -1 : info.getSimSlotIndex();
        } catch (Throwable t) {
            return -1;
        }
    }


    private static void collapse(View group) {
        if (group == null) return;
        if (group.getAlpha() != 0f) group.setAlpha(0f);
        ViewGroup.LayoutParams lp = group.getLayoutParams();
        if (lp != null && !ORIG_LP.containsKey(group)) {
            ORIG_LP.put(group, new int[]{lp.width, lp.height});
        }
        if (lp != null && lp.width != 0) {
            lp.width = 0;
            group.setLayoutParams(lp);
        }
    }


    private static void expand(View group) {
        if (group == null) return;
        boolean changed = false;
        if (group.getVisibility() != View.VISIBLE) { group.setVisibility(View.VISIBLE); changed = true; }
        if (group.getAlpha() != 1f) { group.setAlpha(1f); changed = true; }
        ViewGroup.LayoutParams lp = group.getLayoutParams();
        if (lp != null) {
            int[] orig = ORIG_LP.get(group);
            int w = orig != null ? orig[0] : ViewGroup.LayoutParams.WRAP_CONTENT;
            int h = orig != null ? orig[1] : ViewGroup.LayoutParams.WRAP_CONTENT;
            if (lp.width != w || lp.height != h) {
                lp.width = w;
                lp.height = h;
                group.setLayoutParams(lp);
                changed = true;
            }
        }
        if (changed) group.requestLayout();
    }


    private static void setMobileTypeVisible(ViewGroup root, boolean visible) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View ch = root.getChildAt(i);
            if (ch instanceof ViewGroup) setMobileTypeVisible((ViewGroup) ch, visible);
            if (ID_TYPE == 0 || ch.getId() != ID_TYPE) continue;
            ViewGroup.LayoutParams lp = ch.getLayoutParams();
            if (lp == null) continue;
            if (!ORIG_LP.containsKey(ch)) ORIG_LP.put(ch, new int[]{lp.width, lp.height});
            final boolean show = visible && !COMBINE.containsKey(ch);
            final int targetW = show ? ORIG_LP.get(ch)[0] : 0;
            final float targetAlpha = show ? 1f : 0f;
            boolean changed = false;
            if (lp.width != targetW) { lp.width = targetW; changed = true; }
            if (ch.getAlpha() != targetAlpha) { ch.setAlpha(targetAlpha); changed = true; }
            if (changed) {
                ch.setLayoutParams(lp);
                ch.requestLayout();
            }
        }
    }

    private static boolean isAncestorOf(View maybeAncestor, View v) {
        ViewParent p = v.getParent();
        View cur = p instanceof View ? (View) p : null;
        while (cur != null) {
            if (cur == maybeAncestor) return true;
            ViewParent pp = cur.getParent();
            cur = pp instanceof View ? (View) pp : null;
        }
        return false;
    }


    private static int dataSlot(View v) {
        try {
            android.content.Context ctx = v.getContext();
            android.telephony.SubscriptionManager sm =
                    (android.telephony.SubscriptionManager)
                            ctx.getSystemService(android.content.Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            int subId = android.telephony.SubscriptionManager.getDefaultDataSubscriptionId();
            if (subId == android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID || sm == null) return -1;
            android.telephony.SubscriptionInfo info = sm.getActiveSubscriptionInfo(subId);
            return info == null ? -1 : info.getSimSlotIndex();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static int xOf(View v) {
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        return loc[0];
    }

    private static View findAncestor(View v, String needle, int max) {
        View cur = v;
        for (int i = 0; i < max && cur != null; i++) {
            if (cur.getClass().getName().contains(needle)) return cur;
            ViewParent p = cur.getParent();
            if (!(p instanceof View)) return null;
            cur = (View) p;
        }
        return null;
    }


    private static final Map<View, int[]> BASE_SIZE = new java.util.WeakHashMap<>();


    private static void draw(View v, int barsLevel, int dotsLevel) {
        if (!(v instanceof ImageView)) return;
        final ImageView iv = (ImageView) v;

        int[] base = BASE_SIZE.get(iv);
        if (base == null) {
            int w = 0, h = 0;
            Drawable cur = iv.getDrawable();
            if (cur != null) {
                w = cur.getIntrinsicWidth();
                h = cur.getIntrinsicHeight();
            }
            if (w <= 0 || h <= 0) {
                try {
                    int id = iv.getResources().getIdentifier(
                            "status_bar_mobile_signal_size", "dimen", "com.android.systemui");
                    if (id != 0) w = h = iv.getResources().getDimensionPixelSize(id);
                } catch (Throwable ignored) { }
            }
            if (w <= 0) w = iv.getWidth();
            if (h <= 0) h = iv.getHeight();
            if (w <= 0 || h <= 0) return;
            base = new int[]{w, h};
            BASE_SIZE.put(iv, base);
        }


        iv.setImageDrawable(new BarsDotsDrawable(barsLevel, dotsLevel,
                base[0], base[1], pickColor(iv)));
    }

    private static int pickColor(ImageView view) {
        try {
            ColorStateList tint = view.getImageTintList();
            if (tint != null) {
                int c = tint.getColorForState(view.getDrawableState(), Color.WHITE);
                if (Color.alpha(c) != 0) return c;
            }
        } catch (Throwable ignored) { }
        return Color.WHITE;
    }
}

