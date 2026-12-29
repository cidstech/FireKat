package com.cidstech.firekat.ui;

import android.app.*;
import android.content.Intent;
import android.graphics.Color;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.*;
import org.mozilla.geckoview.*;
import org.mozilla.geckoview.GeckoSession.PromptDelegate.*;

/** Page dialogs (alert, confirm, select, date, file, login...) as native Holo dialogs. */
final class Prompts implements GeckoSession.PromptDelegate {
    private final BrowserActivity a;
    Prompts(BrowserActivity a) { this.a = a; }

    private AlertDialog.Builder dialog(BasePrompt p, String msg, GeckoResult<PromptResponse> r) {
        AlertDialog.Builder b = new AlertDialog.Builder(a);
        if (p.title != null && p.title.length() > 0) b.setTitle(p.title);
        if (msg != null && msg.length() > 0) b.setMessage(msg);
        return b.setOnCancelListener(d -> finish(p, r, null));
    }
    /** Each prompt may be answered only once, whichever of button/cancel arrives first. */
    private static void finish(BasePrompt p, GeckoResult<PromptResponse> r, PromptResponse v) {
        if (v != null) r.complete(v); else if (!p.isComplete()) r.complete(p.dismiss());
    }
    private EditText field(String text, String hint, int type) {
        EditText e = new EditText(a);
        e.setText(text); e.setHint(hint); e.setInputType(type); e.setSingleLine();
        return e;
    }

    @Override public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession s, AlertPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        dialog(p, p.message, r).setPositiveButton(android.R.string.ok, (d, w) -> finish(p, r, null)).show();
        return r;
    }
    @Override public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession s, ButtonPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        dialog(p, p.message, r).setPositiveButton(android.R.string.ok, (d, w) -> finish(p, r, p.confirm(ButtonPrompt.Type.POSITIVE)))
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish(p, r, p.confirm(ButtonPrompt.Type.NEGATIVE))).show();
        return r;
    }
    @Override public GeckoResult<PromptResponse> onTextPrompt(GeckoSession s, TextPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        EditText e = field(p.defaultValue, "", InputType.TYPE_CLASS_TEXT);
        dialog(p, p.message, r).setView(e).setPositiveButton(android.R.string.ok, (d, w) -> finish(p, r, p.confirm(e.getText().toString())))
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish(p, r, null)).show();
        return r;
    }
    @Override public GeckoResult<PromptResponse> onBeforeUnloadPrompt(GeckoSession s, BeforeUnloadPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        dialog(p, "Leave this page? Changes you made may not be saved.", r).setPositiveButton("Leave", (d, w) -> finish(p, r, p.confirm(AllowOrDeny.ALLOW)))
                .setNegativeButton("Stay", (d, w) -> finish(p, r, p.confirm(AllowOrDeny.DENY))).show();
        return r;
    }
    @Override public GeckoResult<PromptResponse> onRepostConfirmPrompt(GeckoSession s, RepostConfirmPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        dialog(p, "Reloading will send the form again, which may repeat a purchase or other action.", r).setPositiveButton("Resend", (d, w) -> finish(p, r, p.confirm(AllowOrDeny.ALLOW)))
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish(p, r, p.confirm(AllowOrDeny.DENY))).show();
        return r;
    }
    @Override public GeckoResult<PromptResponse> onAuthPrompt(GeckoSession s, AuthPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        boolean only = (p.authOptions.flags & AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0;
        EditText user = field(p.authOptions.username, "User name", InputType.TYPE_CLASS_TEXT);
        EditText pass = field(p.authOptions.password, "Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        if (!only) col.addView(user);
        col.addView(pass);
        dialog(p, p.message, r).setView(col).setPositiveButton("Log in", (d, w) -> finish(p, r, only ? p.confirm(pass.getText().toString())
                : p.confirm(user.getText().toString(), pass.getText().toString()))).setNegativeButton(android.R.string.cancel, (d, w) -> finish(p, r, null)).show();
        return r;
    }

    @Override public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession s, ChoicePrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        ArrayList<ChoicePrompt.Choice> flat = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        flatten(p.choices, "", flat, names);
        boolean multi = p.type == ChoicePrompt.Type.MULTIPLE;
        ListView list = new ListView(a);
        list.setAdapter(new ArrayAdapter<String>(a, multi ? android.R.layout.simple_list_item_multiple_choice
                : p.type == ChoicePrompt.Type.MENU ? android.R.layout.simple_list_item_1 : android.R.layout.simple_list_item_single_choice, names) {
            @Override public boolean areAllItemsEnabled() { return false; }
            @Override public boolean isEnabled(int i) { ChoicePrompt.Choice c = flat.get(i); return !c.disabled && !c.separator && c.items == null; }
        });
        list.setChoiceMode(multi ? ListView.CHOICE_MODE_MULTIPLE : ListView.CHOICE_MODE_SINGLE);
        for (int i = 0; i < flat.size(); i++) if (flat.get(i).selected) { list.setItemChecked(i, true); if (!multi) list.setSelection(i); }
        AlertDialog.Builder b = dialog(p, null, r).setView(list);
        if (multi) b.setPositiveButton(android.R.string.ok, (d, w) -> {
            ArrayList<String> ids = new ArrayList<>();
            for (int i = 0; i < flat.size(); i++) if (list.isItemChecked(i)) ids.add(flat.get(i).id);
            finish(p, r, p.confirm(ids.toArray(new String[0])));
        });
        AlertDialog dlg = b.show();
        if (!multi) list.setOnItemClickListener((l, v, i, id) -> { finish(p, r, p.confirm(flat.get(i).id)); dlg.dismiss(); });
        return r;
    }
    private static void flatten(ChoicePrompt.Choice[] in, String pad, List<ChoicePrompt.Choice> out, List<String> names) {
        for (ChoicePrompt.Choice c : in) {
            out.add(c);
            names.add(c.separator ? "\u2014\u2014" : pad + c.label);
            if (c.items != null) flatten(c.items, pad + "    ", out, names);
        }
    }

    @Override public GeckoResult<PromptResponse> onDateTimePrompt(GeckoSession s, DateTimePrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        Calendar c = Calendar.getInstance();
        String fmt = p.type == DateTimePrompt.Type.DATE ? "yyyy-MM-dd" : p.type == DateTimePrompt.Type.MONTH ? "yyyy-MM"
                : p.type == DateTimePrompt.Type.TIME ? "HH:mm" : p.type == DateTimePrompt.Type.WEEK ? "yyyy-'W'ww" : "yyyy-MM-dd'T'HH:mm";
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(fmt, Locale.US);
        if (p.type == DateTimePrompt.Type.WEEK) { c.setFirstDayOfWeek(Calendar.MONDAY); c.setMinimalDaysInFirstWeek(4); f.setCalendar((Calendar) c.clone()); }
        try { if (p.defaultValue != null && p.defaultValue.length() > 0) c.setTime(f.parse(p.defaultValue)); } catch (java.text.ParseException ignored) { }
        boolean wantDate = p.type != DateTimePrompt.Type.TIME, wantTime = p.type == DateTimePrompt.Type.TIME || p.type == DateTimePrompt.Type.DATETIME_LOCAL;
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        DatePicker dp = new DatePicker(a);
        dp.setCalendarViewShown(false);
        dp.updateDate(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        TimePicker tp = new TimePicker(a);
        tp.setIs24HourView(android.text.format.DateFormat.is24HourFormat(a));
        tp.setCurrentHour(c.get(Calendar.HOUR_OF_DAY));
        tp.setCurrentMinute(c.get(Calendar.MINUTE));
        if (wantDate) col.addView(dp);
        if (wantTime) col.addView(tp);
        ScrollView sv = new ScrollView(a);
        sv.addView(col);
        dialog(p, null, r).setView(sv).setPositiveButton("Set", (d, w) -> {
            dp.clearFocus(); tp.clearFocus(); // commits a value still being typed
            c.set(dp.getYear(), dp.getMonth(), dp.getDayOfMonth(), tp.getCurrentHour(), tp.getCurrentMinute());
            finish(p, r, p.confirm(f.format(c.getTime())));
        }).setNeutralButton("Clear", (d, w) -> finish(p, r, p.confirm(""))).setNegativeButton(android.R.string.cancel, (d, w) -> finish(p, r, null)).show();
        return r;
    }

    @Override public GeckoResult<PromptResponse> onColorPrompt(GeckoSession s, ColorPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        int start = Color.BLACK;
        try { start = Color.parseColor(p.defaultValue); } catch (Exception ignored) { }
        int[] rgb = {Color.red(start), Color.green(start), Color.blue(start)};
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        View swatch = new View(a);
        swatch.setBackgroundColor(start);
        col.addView(swatch, new LinearLayout.LayoutParams(-1, Ui.dp(a, 64)));
        for (int i = 0; i < 3; i++) {
            final int ch = i;
            SeekBar bar = new SeekBar(a);
            bar.setMax(255);
            bar.setProgress(rgb[i]);
            bar.setPadding(Ui.dp(a, 24), Ui.dp(a, 12), Ui.dp(a, 24), Ui.dp(a, 12));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar b, int v, boolean u) { rgb[ch] = v; swatch.setBackgroundColor(Color.rgb(rgb[0], rgb[1], rgb[2])); }
                @Override public void onStartTrackingTouch(SeekBar b) { }
                @Override public void onStopTrackingTouch(SeekBar b) { }
            });
            col.addView(bar);
        }
        dialog(p, null, r).setView(col).setPositiveButton("Set", (d, w) -> finish(p, r, p.confirm(String.format(Locale.US, "#%02x%02x%02x", rgb[0], rgb[1], rgb[2]))))
                .setNegativeButton(android.R.string.cancel, (d, w) -> finish(p, r, null)).show();
        return r;
    }

    @Override public GeckoResult<PromptResponse> onFilePrompt(GeckoSession s, FilePrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        String type = p.mimeTypes != null && p.mimeTypes.length == 1 && p.mimeTypes[0].contains("/") ? p.mimeTypes[0] : "*/*";
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE);
        boolean many = p.type == FilePrompt.Type.MULTIPLE;
        if (many) i.putExtra("android.intent.extra.ALLOW_MULTIPLE", true);
        a.startForResult(Intent.createChooser(i, "Choose file"), data -> {
            ArrayList<android.net.Uri> uris = new ArrayList<>();
            if (data != null && many && android.os.Build.VERSION.SDK_INT >= 16 && data.getClipData() != null) {
                for (int k = 0; k < data.getClipData().getItemCount(); k++) uris.add(data.getClipData().getItemAt(k).getUri());
            } else if (data != null && data.getData() != null) uris.add(data.getData());
            if (uris.isEmpty()) finish(p, r, null);
            else finish(p, r, many ? p.confirm(a, uris.toArray(new android.net.Uri[0])) : p.confirm(a, uris.get(0)));
        });
        return r;
    }
    @Override public GeckoResult<PromptResponse> onSharePrompt(GeckoSession s, SharePrompt p) {
        a.share(p.title, (p.text == null ? "" : p.text + " ") + (p.uri == null ? "" : p.uri));
        return GeckoResult.fromValue(p.confirm(SharePrompt.Result.SUCCESS));
    }
    @Override public GeckoResult<PromptResponse> onPopupPrompt(GeckoSession s, PopupPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        if (!Prefs.on(a, "block_popups", true)) return GeckoResult.fromValue(p.confirm(AllowOrDeny.ALLOW));
        dialog(p, "Allow this site to open a pop-up?\n" + p.targetUri, r).setPositiveButton("Allow", (d, w) -> finish(p, r, p.confirm(AllowOrDeny.ALLOW)))
                .setNegativeButton("Block", (d, w) -> finish(p, r, p.confirm(AllowOrDeny.DENY))).show();
        return r;
    }
}
