package br.app.portaria.acesso;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.List;

/*
 * Envio automático no WhatsApp.
 * O app abre o WhatsApp com a foto e a mensagem (compartilhar). Este serviço de
 * acessibilidade, ligado pelo usuário nas configurações do Android, toca no grupo
 * vinculado e no botão de enviar, e depois volta para o app. Só age enquanto há um
 * envio pendente, e só dentro do WhatsApp.
 */
public class WaAuto extends AccessibilityService {
    interface Cb {
        void done(boolean ok);
        void learned(String name);
    }

    static volatile WaAuto self;
    static volatile String group, pkg;
    static volatile long until, lastAct;
    static volatile int sends;
    static volatile boolean picked, searched;
    static volatile String learnPkg;
    static volatile long learnUntil;
    static volatile Cb cb;

    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (group == null && learnPkg == null) return;
            try { check(); } catch (Exception e) { }
            h.postDelayed(this, 600);
        }
    };

    static long now() { return System.currentTimeMillis(); }

    static void start(String g, String p, Cb c) {
        group = g; pkg = p; until = now() + 25000; sends = 0; picked = false; searched = false; lastAct = 0; cb = c;
        WaAuto s = self;
        if (s != null) { s.h.removeCallbacks(s.tick); s.h.postDelayed(s.tick, 800); }
    }

    static void learn(String p, Cb c) {
        learnPkg = p; learnUntil = now() + 180000; cb = c;
        WaAuto s = self;
        if (s != null) { s.h.removeCallbacks(s.tick); s.h.postDelayed(s.tick, 800); }
    }

    /* chamado quando o app volta para a frente */
    static void resumed() {
        if (group != null && sends > 0) finish(true);
    }

    static void finish(boolean ok) {
        if (group == null) return;
        group = null;
        Cb c = cb;
        if (c != null) { try { c.done(ok); } catch (Exception e) { } }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        self = this;
    }

    @Override
    public boolean onUnbind(Intent i) {
        if (self == this) self = null;
        return super.onUnbind(i);
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        try { check(); } catch (Exception x) { }
    }

    void check() {
        if (learnPkg != null) {
            if (now() > learnUntil) learnPkg = null;
            else tryLearn();
        }
        if (group != null) {
            if (now() > until) { finish(false); return; }
            step();
        }
    }

    void back() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(i);
        } catch (Exception e) { }
    }

    AccessibilityNodeInfo root(String p) {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r == null || r.getPackageName() == null || !p.equals(r.getPackageName().toString())) return null;
        return r;
    }

    void tryLearn() {
        String p = learnPkg;
        AccessibilityNodeInfo r = root(p);
        if (r == null) return;
        AccessibilityNodeInfo t = byId(r, p + ":id/conversation_contact_name");
        if (t == null || t.getText() == null) return;
        String n = t.getText().toString().trim();
        if (n.length() == 0) return;
        learnPkg = null;
        Cb c = cb;
        if (c != null) { try { c.learned(n); } catch (Exception e) { } }
        back();
    }

    void step() {
        if (now() - lastAct < 700) return;
        String p = pkg, g = group;
        if (p == null || g == null) return;
        AccessibilityNodeInfo r = root(p);
        if (r == null) return;
        String id = p + ":id/";
        AccessibilityNodeInfo entry = byId(r, id + "entry");
        if (sends > 0 && entry != null && empty(entry.getText())) {
            finish(true);
            back();
            return;
        }
        AccessibilityNodeInfo send = byId(r, id + "send");
        if (send == null) send = byDesc(r, "Enviar", "Send");
        if (send != null && (picked || entry != null)) {
            if (clickUp(send)) { sends++; lastAct = now(); }
            return;
        }
        if (picked) return;
        AccessibilityNodeInfo row = byText(r, g);
        if (row != null) {
            if (clickUp(row)) { picked = true; lastAct = now(); }
            return;
        }
        if (searched) return;
        AccessibilityNodeInfo ed = editable(r);
        if (ed != null) {
            Bundle b = new Bundle();
            b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, g);
            ed.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
            searched = true;
            lastAct = now();
            return;
        }
        AccessibilityNodeInfo s = byId(r, id + "menuitem_search");
        if (s == null) s = byDesc(r, "Pesquisar", "Search");
        if (s != null && clickUp(s)) lastAct = now();
    }

    static boolean empty(CharSequence c) {
        if (c == null) return true;
        String s = c.toString().trim();
        return s.length() == 0 || s.equalsIgnoreCase("Mensagem") || s.equalsIgnoreCase("Message");
    }

    static AccessibilityNodeInfo byId(AccessibilityNodeInfo r, String vid) {
        List<AccessibilityNodeInfo> l = r.findAccessibilityNodeInfosByViewId(vid);
        if (l == null) return null;
        for (AccessibilityNodeInfo n : l) if (n != null && n.isVisibleToUser()) return n;
        return null;
    }

    static AccessibilityNodeInfo byText(AccessibilityNodeInfo r, String t) {
        List<AccessibilityNodeInfo> l = r.findAccessibilityNodeInfosByText(t);
        if (l == null) return null;
        String want = t.trim();
        for (AccessibilityNodeInfo n : l) {
            if (n == null || !n.isVisibleToUser() || n.isEditable()) continue;
            CharSequence x = n.getText();
            if (x == null) x = n.getContentDescription();
            if (x != null && x.toString().trim().equalsIgnoreCase(want)) return n;
        }
        return null;
    }

    static AccessibilityNodeInfo byDesc(AccessibilityNodeInfo n, String a, String b) {
        if (n == null) return null;
        CharSequence d = n.getContentDescription();
        if (d != null && n.isVisibleToUser()) {
            String s = d.toString().trim();
            if (s.equalsIgnoreCase(a) || s.equalsIgnoreCase(b)) return n;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo f = byDesc(n.getChild(i), a, b);
            if (f != null) return f;
        }
        return null;
    }

    static AccessibilityNodeInfo editable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isEditable() && n.isVisibleToUser()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo f = editable(n.getChild(i));
            if (f != null) return f;
        }
        return null;
    }

    static boolean clickUp(AccessibilityNodeInfo n) {
        int k = 0;
        while (n != null && k++ < 8) {
            if (n.isClickable() && n.isEnabled()) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            n = n.getParent();
        }
        return false;
    }
}
