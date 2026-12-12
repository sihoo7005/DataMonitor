package com.drnoob.datamonitor.ui.fragments;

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
import java.util.Calendar;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;

public class HourlyUsageView extends LinearLayout {
    private final Calendar day = Calendar.getInstance();
    private final TextView title;
    private final android.widget.FrameLayout axis;
    private static final int PLOT_HEIGHT = 224;
    private final LinearLayout chart;
    private final LinearLayout hourLabels;
    private final TextView detail;
    private volatile int generation;

    public HourlyUsageView(Context c, AttributeSet attrs) {
        super(c, attrs);
        setOrientation(VERTICAL);
        setPadding(dp(10), dp(16), dp(10), dp(16));
        title = new TextView(c);
        title.setTextAppearance(androidx.appcompat.R.style.TextAppearance_AppCompat_Title);
        addView(title);
        LinearLayout legend = new LinearLayout(c);
        legend.setGravity(Gravity.END);
        addLegend(legend, R.string.label_mobile_data, R.drawable.ic_mobile_overview);
        addLegend(legend, R.string.label_wifi, R.drawable.ic_wifi_overview);
        addView(legend);
        LinearLayout graph = new LinearLayout(c);
        axis = new android.widget.FrameLayout(c);
        graph.addView(axis, new LayoutParams(dp(44), dp(PLOT_HEIGHT + 34)));
        android.widget.FrameLayout plot = new android.widget.FrameLayout(c);
        graph.addView(plot, new LayoutParams(0, dp(PLOT_HEIGHT + 34), 1));
        View grid = new View(c) {
            private final android.graphics.Paint paint = new android.graphics.Paint();
            @Override protected void onDraw(android.graphics.Canvas canvas) {
                paint.setStrokeWidth(dp(1));
                for (int i = 0; i <= 4; i++) {
                    paint.setColor(androidx.core.content.ContextCompat.getColor(c,
                            i == 4 ? R.color.graph_divider_primary : R.color.graph_divider_secondary));
                    float y = dp(10 + PLOT_HEIGHT * i / 4);
                    canvas.drawLine(0, y, getWidth(), y, paint);
                }
                paint.setColor(androidx.core.content.ContextCompat.getColor(c, R.color.graph_divider_primary));
                canvas.drawLine(dp(1), dp(10), dp(1), dp(10 + PLOT_HEIGHT), paint);
            }
        };
        plot.addView(grid, new android.widget.FrameLayout.LayoutParams(-1, -1));
        chart = new LinearLayout(c);
        chart.setGravity(Gravity.BOTTOM);
        chart.setPadding(0, dp(10), 0, 0);
        chart.setBaselineAligned(false);
        android.widget.FrameLayout.LayoutParams chartParams =
                new android.widget.FrameLayout.LayoutParams(-1, dp(PLOT_HEIGHT + 10), Gravity.TOP);
        plot.addView(chart, chartParams);
        hourLabels = new LinearLayout(c);
        hourLabels.setBaselineAligned(false);
        plot.addView(hourLabels, new android.widget.FrameLayout.LayoutParams(-1, dp(24), Gravity.BOTTOM));
        addView(graph);
        detail = new TextView(c);
        addView(detail);
        TextView note = new TextView(c);
        note.setText(R.string.hourly_note);
        addView(note);
    }

    private void addLegend(LinearLayout row, int text, int icon) {
        TextView label = new TextView(getContext());
        label.setText(text);
        label.setTextSize(11);
        label.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0);
        label.setCompoundDrawablePadding(dp(4));
        label.setPadding(dp(8), 0, 0, 0);
        row.addView(label);
    }

    public void setDate(Calendar selected) {
        day.setTimeInMillis(selected.getTimeInMillis());
        if (isAttachedToWindow()) load();
    }

    public void refresh() {
        if (isAttachedToWindow()) load();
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
        title.setText(getResources().getString(R.string.hourly_title_date, DateFormat.getDateInstance().format(day.getTime())));
        axis.removeAllViews();
        detail.setText(R.string.hourly_loading);
        chart.removeAllViews();
        hourLabels.removeAllViews();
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
            max = Math.max(max, Math.max(h.mobile(), h.wifi()));
            sum += h.total();
        }
        long step = 1024L * 1024L;
        while (max / 4.0 > step) step *= 2;
        long ceiling = step * 4;
        chart.removeAllViews();
        hourLabels.removeAllViews();
        axis.removeAllViews();
        int axisWidth = 0;
        for (int i = 0; i <= 4; i++) {
            TextView tick = new TextView(getContext());
            tick.setText(size(ceiling - step * i));
            tick.setTextSize(10);
            tick.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            tick.setPadding(0, 0, dp(3), 0);
            axisWidth = Math.max(axisWidth, (int)Math.ceil(tick.getPaint().measureText(
                    tick.getText().toString())) + dp(4));
            android.widget.FrameLayout.LayoutParams position =
                    new android.widget.FrameLayout.LayoutParams(-1, dp(20));
            position.topMargin = dp(PLOT_HEIGHT * i / 4);
            axis.addView(tick, position);
        }
        android.view.ViewGroup.LayoutParams axisParams = axis.getLayoutParams();
        axisParams.width = axisWidth;
        axis.setLayoutParams(axisParams);
        detail.setText(getResources().getString(R.string.hourly_total, size(sum)));
        for (int i = 0; i < hours.size(); i += 2) {
            TextView label = new TextView(getContext());
            label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            label.setTextSize(9);
            label.setSingleLine();
            label.setIncludeFontPadding(false);
            label.setText(new SimpleDateFormat("HH", Locale.getDefault()).format(new Date(hours.get(i).start)));
            hourLabels.addView(label, new LayoutParams(0, -1, Math.min(2, hours.size() - i)));
        }
        for (Hour h : hours) {
            LinearLayout column = new LinearLayout(getContext());
            column.setOrientation(VERTICAL);
            column.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            chart.addView(column, new LayoutParams(0, -1, 1));
            LinearLayout bars = new LinearLayout(getContext());
            bars.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            bars.setBaselineAligned(false);
            bars.setPadding(dp(1), 0, dp(1), 0);
            column.addView(bars, new LayoutParams(-1, dp(PLOT_HEIGHT)));
            addBar(bars, h.mobile(), ceiling, 0xff0dc5ff, 0xff3e51ff);
            addBar(bars, h.wifi(), ceiling, 0xff66daff, 0xff00ff38);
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

    private void addBar(LinearLayout parent, long bytes, long ceiling, int top, int bottom) {
        View bar = new View(getContext());
        android.graphics.drawable.GradientDrawable fill = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        fill.setCornerRadius(dp(2));
        bar.setBackground(fill);
        int height = bytes == 0 ? 0 : Math.max(dp(2), (int)Math.round(dp(PLOT_HEIGHT) * ((double)bytes / ceiling)));
        LayoutParams params = new LayoutParams(0, height, 1);
        if (parent.getChildCount() == 0) params.setMarginEnd(dp(1));
        parent.addView(bar, params);
    }
}
