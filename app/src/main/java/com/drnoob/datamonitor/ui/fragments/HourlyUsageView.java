package com.drnoob.datamonitor.ui.fragments;

import android.app.DatePickerDialog;
import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.drnoob.datamonitor.R;
import com.drnoob.datamonitor.utils.NetworkStatsHelper;
import com.google.android.material.button.MaterialButton;
import java.util.Calendar;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;

public class HourlyUsageView extends LinearLayout {
    private final Calendar day = Calendar.getInstance();
    private final MaterialButton date;
    private final LinearLayout chart;
    private final TextView detail;
    private volatile int generation;

    public HourlyUsageView(Context c, AttributeSet attrs) {
        super(c, attrs);
        setOrientation(VERTICAL);
        setPadding(dp(16), dp(16), dp(16), dp(16));
        TextView title = new TextView(c);
        title.setText(R.string.hourly_title);
        title.setTextAppearance(androidx.appcompat.R.style.TextAppearance_AppCompat_Title);
        addView(title);
        LinearLayout controls = new LinearLayout(c);
        date = new MaterialButton(c);
        controls.addView(date, new LayoutParams(0, -2, 1));
        MaterialButton refresh = new MaterialButton(c);
        refresh.setText(R.string.hourly_refresh);
        controls.addView(refresh, new LayoutParams(-2, -2));
        addView(controls);
        TextView legend = new TextView(c);
        legend.setText(R.string.hourly_legend);
        addView(legend);
        chart = new LinearLayout(c);
        chart.setGravity(Gravity.BOTTOM);
        addView(chart, new LayoutParams(-1, dp(150)));
        detail = new TextView(c);
        addView(detail);
        TextView note = new TextView(c);
        note.setText(R.string.hourly_note);
        addView(note);
        refresh.setOnClickListener(v -> load());
        date.setOnClickListener(v -> {
            DatePickerDialog picker = new DatePickerDialog(c, (view,y,m,d) -> {
                day.set(y,m,d); load();
            }, day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH));
            picker.getDatePicker().setMaxDate(System.currentTimeMillis());
            picker.show();
        });
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); load(); }
    @Override protected void onDetachedFromWindow() { generation++; super.onDetachedFromWindow(); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private String size(long n) { return android.text.format.Formatter.formatShortFileSize(getContext(), n); }
    private String time(long n) { return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(n)); }
    private static class Hour {
        long start, end, mobileRx, mobileTx, wifiRx, wifiTx;
        boolean available;
        long mobile() { return mobileRx + mobileTx; }
        long wifi() { return wifiRx + wifiTx; }
        long total() { return mobile() + wifi(); }
    }

    private void load() {
        int request = ++generation;
        date.setText(DateFormat.getDateInstance().format(day.getTime()));
        detail.setText(R.string.hourly_loading);
        chart.removeAllViews();
        Calendar start = (Calendar) day.clone();
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        Calendar next = (Calendar) start.clone();
        next.add(Calendar.DATE, 1);
        Context c = getContext().getApplicationContext();
        new Thread(() -> {
            List<Hour> hours = new ArrayList<>();
            try {
                NetworkStatsManager manager = (NetworkStatsManager) c.getSystemService(Context.NETWORK_STATS_SERVICE);
                String subscriber = NetworkStatsHelper.getSubscriberId(c);
                long now = System.currentTimeMillis();
                while (start.before(next)) {
                    if (request != generation) return;
                    Hour h = new Hour();
                    h.start = start.getTimeInMillis();
                    start.add(Calendar.HOUR_OF_DAY, 1);
                    h.end = Math.min(start.getTimeInMillis(), next.getTimeInMillis());
                    if (h.start < now) {
                        long end = Math.min(h.end, now);
                        NetworkStats.Bucket m = manager.querySummaryForDevice(ConnectivityManager.TYPE_MOBILE, subscriber, h.start, end);
                        NetworkStats.Bucket w = manager.querySummaryForDevice(ConnectivityManager.TYPE_WIFI, null, h.start, end);
                        if (m == null || w == null) throw new IllegalStateException();
                        h.mobileRx = m.getRxBytes(); h.mobileTx = m.getTxBytes();
                        h.wifiRx = w.getRxBytes(); h.wifiTx = w.getTxBytes();
                        h.available = true;
                    }
                    hours.add(h);
                }
                post(() -> { if (request == generation && isAttachedToWindow()) render(hours); });
            } catch (Exception e) {
                post(() -> { if (request == generation && isAttachedToWindow()) detail.setText(R.string.hourly_error); });
            }
        }, "hourly-usage").start();
    }
    private void render(List<Hour> hours) {
        long max = 1, sum = 0;
        for (Hour h : hours) {
            max = Math.max(max, h.total());
            sum += h.total();
        }
        chart.removeAllViews();
        detail.setText(getResources().getString(R.string.hourly_total, size(sum)));
        for (int i = 0; i < hours.size(); i++) {
            Hour h = hours.get(i);
            LinearLayout column = new LinearLayout(getContext());
            column.setOrientation(VERTICAL);
            column.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            chart.addView(column, new LayoutParams(0, -1, 1));
            LinearLayout stack = new LinearLayout(getContext());
            stack.setOrientation(VERTICAL);
            stack.setGravity(Gravity.BOTTOM);
            column.addView(stack, new LayoutParams(-1, dp(120)));
            addBar(stack, (int)Math.round(dp(115) * ((double)h.wifi() / max)), 0xff009b75);
            addBar(stack, (int)Math.round(dp(115) * ((double)h.mobile() / max)), 0xff3e51ff);
            TextView label = new TextView(getContext());
            label.setGravity(Gravity.CENTER);
            label.setTextSize(9);
            label.setSingleLine();
            if (i % 4 == 0) label.setText(new SimpleDateFormat("HH", Locale.getDefault()).format(new Date(h.start)));
            column.addView(label, new LayoutParams(-1, dp(22)));
            if (h.available) {
                String summary = getResources().getString(R.string.hourly_detail,
                        time(h.start), time(h.end), size(h.mobile()), size(h.wifi()),
                        size(h.mobileRx + h.wifiRx), size(h.mobileTx + h.wifiTx));
                column.setContentDescription(summary);
                column.setFocusable(true);
                column.setOnClickListener(v -> detail.setText(summary));
            } else {
                column.setContentDescription(time(h.start) + " " + getResources().getString(R.string.hourly_future));
            }
        }
    }

    private void addBar(LinearLayout parent, int height, int color) {
        View bar = new View(getContext());
        bar.setBackgroundColor(color);
        LayoutParams params = new LayoutParams(-1, height);
        params.setMargins(dp(1), 0, dp(1), 0);
        parent.addView(bar, params);
    }
}
