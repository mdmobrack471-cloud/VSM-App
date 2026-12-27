package com.vsmapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public final class MainActivity extends Activity {
    private VoterDatabase database;
    private VoterAdapter adapter;
    private EditText searchField;
    private TextView countView;
    private TextView emptyView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        database = new VoterDatabase(this);
        buildScreen();
        refreshList();
    }

    @Override
    protected void onDestroy() {
        database.close();
        super.onDestroy();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(8));
        root.setBackgroundColor(0xFFF4F7F5);

        TextView title = new TextView(this);
        title.setText(R.string.app_title);
        title.setTextSize(22);
        title.setTextColor(0xFF124D3E);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        searchField = new EditText(this);
        searchField.setSingleLine(true);
        searchField.setTextSize(16);
        searchField.setHint(R.string.search_hint);
        searchField.setPadding(dp(12), dp(4), dp(12), dp(4));
        LinearLayout.LayoutParams searchParams = matchWrap();
        searchParams.topMargin = dp(12);
        root.addView(searchField, searchParams);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        countView = new TextView(this);
        countView.setTextSize(14);
        countView.setTextColor(0xFF455A52);
        toolbar.addView(countView, new LinearLayout.LayoutParams(0, dp(52), 1));
        Button addButton = new Button(this);
        addButton.setText(R.string.add_voter);
        addButton.setOnClickListener(view -> showEditor(null));
        toolbar.addView(addButton, wrapWrap());
        root.addView(toolbar, matchWrap());

        ListView listView = new ListView(this);
        listView.setDividerHeight(dp(8));
        listView.setDivider(null);
        emptyView = new TextView(this);
        emptyView.setText(R.string.empty_list);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setTextSize(16);
        emptyView.setPadding(dp(20), dp(24), dp(20), dp(24));
        emptyView.setTextColor(0xFF66736D);
        listView.setEmptyView(emptyView);
        adapter = new VoterAdapter();
        listView.setAdapter(adapter);
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                refreshList();
            }

            @Override
            public void afterTextChanged(Editable value) {}
        });
        setContentView(root);
    }

    private void refreshList() {
        adapter.setVoters(database.find(searchField == null ? "" : searchField.getText().toString()));
        countView.setText(getString(R.string.voter_count, database.count()));
        emptyView.setText(searchField != null && searchField.length() > 0
                ? R.string.empty_search : R.string.empty_list);
    }

    private void showEditor(Voter voter) {
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), dp(8), dp(20), 0);

        EditText name = field(fields, R.string.name);
        EditText voterId = field(fields, R.string.voter_id);
        EditText guardian = field(fields, R.string.guardian);
        EditText serial = field(fields, R.string.serial);
        EditText area = field(fields, R.string.area);

        if (voter != null) {
            name.setText(voter.name);
            voterId.setText(voter.voterId);
            guardian.setText(voter.guardian);
            serial.setText(voter.serial);
            area.setText(voter.area);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(voter == null ? R.string.add_voter : R.string.edit)
                .setView(fields)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String cleanName = name.getText().toString().trim();
                    String cleanId = voterId.getText().toString().trim();
                    if (cleanName.isEmpty() || cleanId.isEmpty()) {
                        name.setError(cleanName.isEmpty() ? getString(R.string.required_fields) : null);
                        voterId.setError(cleanId.isEmpty() ? getString(R.string.required_fields) : null);
                        return;
                    }

                    Voter updated = new Voter(
                            voter == null ? 0 : voter.id,
                            cleanName,
                            cleanId,
                            guardian.getText().toString().trim(),
                            serial.getText().toString().trim(),
                            area.getText().toString().trim());
                    if (!database.save(updated)) {
                        voterId.setError(getString(R.string.duplicate_id));
                        return;
                    }
                    dialog.dismiss();
                    refreshList();
                }));
        dialog.show();
    }

    private EditText field(LinearLayout container, int hintResource) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextSize(16);
        input.setHint(hintResource);
        container.addView(input, matchWrap());
        return input;
    }

    private void confirmDelete(Voter voter) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_title)
                .setMessage(R.string.delete_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    database.delete(voter.id);
                    refreshList();
                })
                .show();
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class VoterAdapter extends BaseAdapter {
        private List<Voter> voters;

        void setVoters(List<Voter> voters) {
            this.voters = voters;
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return voters == null ? 0 : voters.size();
        }

        @Override
        public Voter getItem(int position) {
            return voters.get(position);
        }

        @Override
        public long getItemId(int position) {
            return getItem(position).id;
        }

        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            Voter voter = getItem(position);
            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(10), dp(14), dp(8));
            card.setBackgroundColor(0xFFFFFFFF);

            TextView name = new TextView(MainActivity.this);
            name.setText(voter.name);
            name.setTextSize(18);
            name.setTextColor(0xFF183D32);
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(name, matchWrap());
            addDetail(card, getString(R.string.voter_id) + ": " + voter.voterId);
            if (!voter.guardian.isEmpty()) {
                addDetail(card, getString(R.string.guardian_value, voter.guardian));
            }
            if (!voter.serial.isEmpty()) {
                addDetail(card, getString(R.string.serial_value, voter.serial));
            }
            if (!voter.area.isEmpty()) {
                addDetail(card, getString(R.string.area_value, voter.area));
            }

            LinearLayout actions = new LinearLayout(MainActivity.this);
            actions.setGravity(Gravity.END);
            Button edit = new Button(MainActivity.this);
            edit.setText(R.string.edit);
            edit.setOnClickListener(view -> showEditor(voter));
            Button delete = new Button(MainActivity.this);
            delete.setText(R.string.delete);
            delete.setOnClickListener(view -> confirmDelete(voter));
            actions.addView(edit, wrapWrap());
            actions.addView(delete, wrapWrap());
            card.addView(actions, matchWrap());
            return card;
        }

        private void addDetail(LinearLayout container, String text) {
            TextView detail = new TextView(MainActivity.this);
            detail.setText(text);
            detail.setTextSize(14);
            detail.setTextColor(0xFF52625A);
            container.addView(detail, matchWrap());
        }
    }
}
