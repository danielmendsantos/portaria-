package br.app.portaria.acesso;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.text.Normalizer;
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
    static volatile String diag = "";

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
        diag = self == null ? "o serviço de envio automático não está ativo no Android" : "o WhatsApp não abriu";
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
        if (sends == 0 && !picked) diag = "não achei o grupo \"" + g + "\" na lista do WhatsApp";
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
            if (clickUp(send)) { sends++; lastAct = now(); diag = "o WhatsApp não confirmou o envio"; }
            return;
        }
        if (picked) return;
        AccessibilityNodeInfo row = byText(r, g);
        if (row != null) {
            if (clickUp(row)) { picked = true; lastAct = now(); diag = "achei o grupo, mas não achei o botão de enviar"; }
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

    /* compara sem acento, maiúscula, emoji, espaço e pontuação */
    static String fold(CharSequence c) {
        if (c == null) return "";
        String s = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).toLowerCase();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) b.append(ch);
        }
        return b.toString();
    }

    static AccessibilityNodeInfo best;
    static int bestScore;

    static AccessibilityNodeInfo byText(AccessibilityNodeInfo r, String t) {
        String want = fold(t);
        if (want.length() == 0) return null;
        best = null; bestScore = 0;
        walk(r, want, 0);
        return best;
    }

    static void walk(AccessibilityNodeInfo n, String want, int depth) {
        if (n == null || depth > 40) return;
        if (n.isVisibleToUser() && !n.isEditable()) {
            String x = fold(n.getText());
            int sc = 0;
            if (x.length() > 0) {
                if (x.equals(want)) sc = 3;
                else if (want.length() >= 4 && x.startsWith(want)) sc = 2;
                else if (x.length() >= 4 && want.startsWith(x)) sc = 1;
            }
            if (sc > bestScore) { best = n; bestScore = sc; }
        }
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), want, depth + 1);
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
