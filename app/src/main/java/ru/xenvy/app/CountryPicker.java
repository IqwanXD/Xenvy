package ru.xenvy.app;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.List;

/** Dropdown pilih negara: popup kecil tepat di bawah tombol negara (bendera, nama, jumlah proxy). */
final class CountryPicker {

    interface Listener {
        /** code null = semua negara. */
        void onPick(String code, String name);
    }

    static final String ALL_LABEL = "Semua negara";

    private static final int ROW_DP = 46;
    private static final int MAX_HEIGHT_DP = 300;

    private CountryPicker() {
    }

    static void show(final Context context, View anchor, List<ProxyController.Country> countries,
                     final String current, final Listener listener) {
        final List<ProxyController.Country> items = new ArrayList<>();
        items.add(null); // baris pertama: semua negara
        items.addAll(countries);

        int pad = Ui.dp(context, 6);
        ListView list = new ListView(context);
        list.setDividerHeight(0);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setSelector(android.R.color.transparent);
        list.setPadding(pad, pad, pad, pad);
        list.setClipToPadding(true);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setAdapter(new CountryAdapter(context, items, current));

        int height = Math.min(items.size() * Ui.dp(context, ROW_DP), Ui.dp(context, MAX_HEIGHT_DP))
                + 2 * pad;

        final PopupWindow popup = new PopupWindow(list, anchor.getWidth(), height, true);
        popup.setBackgroundDrawable(Ui.rounded(Ui.CARD, Ui.dp(context, 16), Ui.CARD_STROKE, Ui.dp(context, 1)));
        popup.setOutsideTouchable(true);
        popup.setElevation(Ui.dp(context, 8));
        popup.setAnimationStyle(R.style.PopupDropdown);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                ProxyController.Country c = items.get(position);
                popup.dismiss();
                if (c == null) {
                    listener.onPick(null, ALL_LABEL);
                } else {
                    listener.onPick(c.code, c.name);
                }
            }
        });

        popup.showAsDropDown(anchor, 0, Ui.dp(context, 6));
    }

    private static final class CountryAdapter extends BaseAdapter {
        private final Context context;
        private final List<ProxyController.Country> items;
        private final String current;

        CountryAdapter(Context context, List<ProxyController.Country> items, String current) {
            this.context = context;
            this.items = items;
            this.current = current;
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Object getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ProxyController.Country c = items.get(position);
            String code = c == null ? null : c.code;
            boolean selected = (code == null && current == null)
                    || (code != null && code.equals(current));

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int ph = Ui.dp(context, 10);
            int pw = Ui.dp(context, 12);
            row.setPadding(pw, ph, pw, ph);
            row.setBackground(Ui.rounded(selected ? Ui.CARD_SELECTED : Color.TRANSPARENT,
                    Ui.dp(context, 12), selected ? Ui.BLUE : Color.TRANSPARENT, selected ? Ui.dp(context, 1) : 0));

            ImageView flag = new ImageView(context);
            flag.setScaleType(ImageView.ScaleType.FIT_XY);
            flag.setImageResource(Ui.flagResId(context, code));
            row.addView(flag, new LinearLayout.LayoutParams(Ui.dp(context, 30), Ui.dp(context, 20)));

            TextView name = new TextView(context);
            name.setText(c == null ? ALL_LABEL : c.name);
            name.setTextColor(Ui.TEXT_MAIN);
            name.setTextSize(15);
            name.setTypeface(Ui.font(context));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            nlp.leftMargin = Ui.dp(context, 12);
            row.addView(name, nlp);

            if (c != null) {
                TextView count = new TextView(context);
                count.setText(c.count + " proxy");
                count.setTextColor(Ui.TEXT_SUB);
                count.setTextSize(12);
                count.setTypeface(Ui.font(context));
                row.addView(count);
            }
            return row;
        }
    }
}
