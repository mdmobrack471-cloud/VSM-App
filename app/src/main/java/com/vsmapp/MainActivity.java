package com.vsmapp;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.android.gms.tasks.Tasks;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK_PDF = 41;
    private static final int REQUEST_BLUETOOTH_PERMISSION = 42;
    private static final int REQUEST_ENABLE_BLUETOOTH = 43;
    private static final int MAX_PDF_BYTES = 20 * 1024 * 1024;
    private static final int IMPORT_BATCH_SIZE = 100;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final List<Voter> importRows = new ArrayList<>();
    private final List<Voter> voters = new ArrayList<>();
    private FirebaseAuth firebaseAuth;
    private SupabaseClient supabase;
    private VoterAdapter adapter;
    private EditText searchField;
    private TextView statusView;
    private TextView countView;
    private TextView emptyView;
    private LinearLayout authPanel;
    private LinearLayout adminActions;
    private Button signOutButton;
    private String role = "";
    private String firebaseToken = "";
    private String configuredPrinter = "";
    private int requestNumber;
    private Runnable pendingSearch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        PDFBoxResourceLoader.init(getApplicationContext());
        configuredPrinter = getPreferences(MODE_PRIVATE).getString("printer_address", "");
        initializeCloudServices();
        buildScreen();
        restoreExistingSession();
    }

    @Override
    protected void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }

    private void initializeCloudServices() {
        try {
            supabase = new SupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY);
        } catch (IllegalStateException error) {
            showToast(error.getMessage());
        }
        if (BuildConfig.FIREBASE_API_KEY.isEmpty()
                || BuildConfig.FIREBASE_APP_ID.isEmpty()
                || BuildConfig.FIREBASE_PROJECT_ID.isEmpty()) {
            showToast("Firebase config is missing. Set the documented Gradle properties.");
            return;
        }
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseOptions options = new FirebaseOptions.Builder()
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                    .build();
            FirebaseApp.initializeApp(this, options);
        }
        firebaseAuth = FirebaseAuth.getInstance();
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(12), dp(16), dp(8));
        root.setBackgroundColor(0xFFF4F7F5);

        TextView title = new TextView(this);
        title.setText("VSM-App | ভোটার ব্যবস্থাপনা");
        title.setTextSize(22);
        title.setTextColor(0xFF124D3E);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title, matchWrap());

        statusView = new TextView(this);
        statusView.setTextColor(0xFF52625A);
        statusView.setTextSize(14);
        root.addView(statusView, matchWrap());

        authPanel = new LinearLayout(this);
        authPanel.setGravity(Gravity.CENTER_VERTICAL);
        Button adminLogin = button("Admin Login");
        adminLogin.setOnClickListener(view -> showLoginDialog("admin"));
        Button userLogin = button("User Login");
        userLogin.setOnClickListener(view -> showLoginDialog("user"));
        authPanel.addView(adminLogin, new LinearLayout.LayoutParams(0, dp(52), 1));
        authPanel.addView(userLogin, new LinearLayout.LayoutParams(0, dp(52), 1));
        root.addView(authPanel, matchWrap());

        adminActions = new LinearLayout(this);
        adminActions.setOrientation(LinearLayout.HORIZONTAL);
        Button upload = button("PDF Upload");
        upload.setOnClickListener(view -> pickPdf());
        Button preview = button("Import Preview");
        preview.setOnClickListener(view -> showImportPreview());
        Button backup = button("Cloud Backup");
        backup.setOnClickListener(view -> createCloudBackup());
        adminActions.addView(upload, new LinearLayout.LayoutParams(0, dp(52), 1));
        adminActions.addView(preview, new LinearLayout.LayoutParams(0, dp(52), 1));
        adminActions.addView(backup, new LinearLayout.LayoutParams(0, dp(52), 1));
        root.addView(adminActions, matchWrap());

        LinearLayout actions = new LinearLayout(this);
        Button printer = button("Bluetooth Printer");
        printer.setOnClickListener(view -> openPrinterSettings());
        Button refresh = button("Refresh");
        refresh.setOnClickListener(view -> refreshVoters());
        actions.addView(printer, new LinearLayout.LayoutParams(0, dp(52), 1));
        actions.addView(refresh, new LinearLayout.LayoutParams(0, dp(52), 1));
        root.addView(actions, matchWrap());

        searchField = new EditText(this);
        searchField.setSingleLine(true);
        searchField.setTextSize(16);
        searchField.setHint("বাংলা / English: নাম, পিতা-মাতা, ক্রমিক বা ঠিকানা");
        searchField.setPadding(dp(12), dp(4), dp(12), dp(4));
        root.addView(searchField, matchWrap());

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        countView = new TextView(this);
        countView.setTextSize(14);
        countView.setTextColor(0xFF455A52);
        toolbar.addView(countView, new LinearLayout.LayoutParams(0, dp(44), 1));
        signOutButton = button("Sign out");
        signOutButton.setOnClickListener(view -> signOut());
        toolbar.addView(signOutButton, wrapWrap());
        root.addView(toolbar, matchWrap());

        ListView listView = new ListView(this);
        listView.setDividerHeight(dp(8));
        listView.setDivider(null);
        emptyView = new TextView(this);
        emptyView.setText("প্রথমে Login করে ভোটার খুঁজুন।");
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
                scheduleSearch();
            }

            @Override
            public void afterTextChanged(Editable value) {}
        });
        setContentView(root);
    }

    private void renderSession() {
        boolean signedIn = firebaseAuth != null && firebaseAuth.getCurrentUser() != null
                && !firebaseToken.isEmpty();
        statusView.setText(signedIn
                ? "Signed in as " + role + " · " + firebaseAuth.getCurrentUser().getEmail()
                : "Sign in with your Firebase account to access voter records.");
        authPanel.setVisibility(signedIn ? View.GONE : View.VISIBLE);
        adminActions.setVisibility(signedIn && "admin".equals(role) ? View.VISIBLE : View.GONE);
        signOutButton.setVisibility(signedIn ? View.VISIBLE : View.GONE);
        if (adapter != null) {
            adapter.setVoters(voters);
            countView.setText(signedIn ? "Voters: " + voters.size() : "Not signed in");
            emptyView.setText(signedIn ? "কোনো ভোটার পাওয়া যায়নি।" : "প্রথমে Login করে ভোটার খুঁজুন।");
        }
    }

    private void showLoginDialog(String requestedRole) {
        if (firebaseAuth == null) {
            showToast("Firebase configuration is required before signing in.");
            return;
        }
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), dp(4), dp(20), 0);
        EditText email = field(fields, "Email");
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        EditText password = field(fields, "Password");
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(requestedRole.equals("admin") ? "Admin Login" : "User Login")
                .setView(fields)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Sign in", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String emailValue = email.getText().toString().trim();
                    String passwordValue = password.getText().toString();
                    if (emailValue.isEmpty() || passwordValue.isEmpty()) {
                        email.setError(emailValue.isEmpty() ? "Required" : null);
                        password.setError(passwordValue.isEmpty() ? "Required" : null);
                        return;
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    firebaseAuth.signInWithEmailAndPassword(emailValue, passwordValue)
                            .addOnSuccessListener(result -> {
                                dialog.dismiss();
                                verifyFirebaseRole(requestedRole);
                            })
                            .addOnFailureListener(error -> {
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                showToast("Sign in failed: " + error.getMessage());
                            });
                }));
        dialog.show();
    }

    private void restoreExistingSession() {
        FirebaseUser user = firebaseAuth == null ? null : firebaseAuth.getCurrentUser();
        if (user == null) {
            renderSession();
            return;
        }
        user.getIdToken(false).addOnSuccessListener(result -> {
            Object claim = result.getClaims().get("vsm_role");
            String assignedRole = claim == null ? "" : String.valueOf(claim).toLowerCase();
            if (!"admin".equals(assignedRole) && !"user".equals(assignedRole)) {
                firebaseAuth.signOut();
                requestNumber++;
                firebaseToken = "";
                role = "";
                voters.clear();
                renderSession();
                showToast("This account has no valid VSM-App role.");
                return;
            }
            role = assignedRole;
            firebaseToken = result.getToken();
            renderSession();
            refreshVoters();
        }).addOnFailureListener(error -> {
            renderSession();
            showToast("Could not restore Firebase session: " + error.getMessage());
        });
    }

    private void verifyFirebaseRole(String requestedRole) {
        FirebaseUser user = firebaseAuth.getCurrentUser();
        if (user == null) {
            showToast("Firebase sign-in completed without a user.");
            return;
        }
        user.getIdToken(true).addOnSuccessListener(result -> {
            Object claim = result.getClaims().get("vsm_role");
            String assignedRole = claim == null ? "" : String.valueOf(claim).toLowerCase();
            if (!requestedRole.equals(assignedRole)) {
                firebaseAuth.signOut();
                requestNumber++;
                firebaseToken = "";
                role = "";
                voters.clear();
                renderSession();
                showToast("This Firebase account is not assigned the " + requestedRole + " role.");
                return;
            }
            role = assignedRole;
            firebaseToken = result.getToken();
            voters.clear();
            renderSession();
            refreshVoters();
        }).addOnFailureListener(error -> showToast("Could not verify Firebase role: " + error.getMessage()));
    }

    private void signOut() {
        if (firebaseAuth != null) {
            firebaseAuth.signOut();
        }
        requestNumber++;
        firebaseToken = "";
        role = "";
        voters.clear();
        renderSession();
    }

    private void scheduleSearch() {
        if (pendingSearch != null) {
            mainHandler.removeCallbacks(pendingSearch);
        }
        pendingSearch = this::refreshVoters;
        mainHandler.postDelayed(pendingSearch, 450);
    }

    private void refreshVoters() {
        if (supabase == null || firebaseToken.isEmpty()) {
            renderSession();
            return;
        }
        String term = searchField == null ? "" : searchField.getText().toString();
        int sequence = ++requestNumber;
        io.execute(() -> {
            try {
                List<Voter> result = supabase.search(term, freshToken());
                mainHandler.post(() -> {
                    if (sequence != requestNumber || isFinishing()) {
                        return;
                    }
                    voters.clear();
                    voters.addAll(result);
                    renderSession();
                });
            } catch (IOException | JSONException error) {
                mainHandler.post(() -> showToast("Voter search failed: " + error.getMessage()));
            }
        });
    }

    private void pickPdf() {
        if (!"admin".equals(role)) {
            showToast("Only an Admin can upload or import voter-list PDFs.");
            return;
        }
        if (firebaseToken.isEmpty()) {
            showToast("Sign in before uploading voter-list PDFs.");
            return;
        }
        if (supabase == null) {
            showToast("Supabase URL and publishable key are required before upload.");
            return;
        }
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.setType("application/pdf");
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(picker, PICK_PDF);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_PDF && resultCode == RESULT_OK && data != null
                && data.getData() != null) {
            android.net.Uri uri = data.getData();
            io.execute(() -> processPdf(uri));
        } else if (requestCode == REQUEST_ENABLE_BLUETOOTH && resultCode != RESULT_OK) {
            showToast("Bluetooth must be enabled to select a printer.");
        }
    }

    private void processPdf(android.net.Uri uri) {
        try {
            if (!"admin".equals(role)) {
                throw new IOException("Only an Admin can upload or import voter-list PDFs.");
            }
            if (supabase == null || firebaseAuth.getCurrentUser() == null) {
                throw new IOException("Firebase and Supabase configuration is required.");
            }
            byte[] bytes = readPdf(uri);
            String filename = "voter-list-" + System.currentTimeMillis() + ".pdf";
            String uid = firebaseAuth.getCurrentUser().getUid();
            supabase.uploadPdf(uid, filename, bytes, freshToken());

            String text;
            try (PDDocument document = PDDocument.load(bytes)) {
                text = new PDFTextStripper().getText(document);
            }
            List<VoterImportParser.Row> parsedRows = VoterImportParser.parse(text);
            List<Voter> parsed = new ArrayList<>();
            for (VoterImportParser.Row row : parsedRows) {
                parsed.add(new Voter("", row.serialNo, row.name, row.fatherName,
                        row.motherName, row.address));
            }
            mainHandler.post(() -> {
                importRows.clear();
                importRows.addAll(parsed);
                showToast("PDF uploaded. " + parsed.size() + " rows are ready to preview.");
                showImportPreview();
            });
        } catch (IOException error) {
            mainHandler.post(() -> showToast("PDF upload/import failed: " + error.getMessage()));
        }
    }

    private byte[] readPdf(android.net.Uri uri) throws IOException {
        try (InputStream input = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            if (input == null) {
                throw new IOException("Selected PDF cannot be opened.");
            }
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_PDF_BYTES) {
                    throw new IOException("PDF exceeds the 20 MB upload limit.");
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }

    private void showImportPreview() {
        if (!"admin".equals(role)) {
            showToast("Only an Admin can import voter records.");
            return;
        }
        if (firebaseToken.isEmpty()) {
            showToast("Sign in before importing voter records.");
            return;
        }
        if (supabase == null) {
            showToast("Supabase URL and publishable key are required before import.");
            return;
        }
        if (importRows.isEmpty()) {
            showToast("Upload a text-based voter PDF first; scanned PDFs need OCR.");
            return;
        }
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(12), dp(8), dp(12), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(rows);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Import Preview · " + importRows.size() + " rows")
                .setView(scroll)
                .setNegativeButton("Close", null)
                .setPositiveButton("Import all", null)
                .create();
        final Runnable[] renderRows = new Runnable[1];
        renderRows[0] = () -> {
            rows.removeAllViews();
            for (int index = 0; index < importRows.size(); index++) {
                final int rowIndex = index;
                Voter voter = importRows.get(index);
                TextView summary = new TextView(this);
                summary.setText((index + 1) + ". " + voter.serialNo + "  " + voter.name
                        + "\n" + voter.fatherName + " · " + voter.motherName + "\n" + voter.address);
                summary.setTextColor(0xFF183D32);
                summary.setPadding(dp(8), dp(8), dp(8), dp(2));
                rows.addView(summary, matchWrap());
                LinearLayout rowActions = new LinearLayout(this);
                Button edit = button("Edit row");
                edit.setOnClickListener(view -> editImportRow(rowIndex, () -> renderRows[0].run()));
                Button remove = button("Remove");
                remove.setOnClickListener(view -> {
                    importRows.remove(rowIndex);
                    dialog.setTitle("Import Preview · " + importRows.size() + " rows");
                    renderRows[0].run();
                });
                rowActions.addView(edit);
                rowActions.addView(remove);
                rows.addView(rowActions, matchWrap());
                View divider = new View(this);
                divider.setBackgroundColor(0xFFDDE5E0);
                rows.addView(divider, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            }
        };
        renderRows[0].run();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    if (!importRows.isEmpty()) {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                        importRows(dialog);
                    }
                }));
        dialog.show();
    }

    private void editImportRow(int index, Runnable onSaved) {
        Voter old = importRows.get(index);
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.setPadding(dp(20), dp(4), dp(20), 0);
        EditText serial = field(fields, "Serial number");
        EditText name = field(fields, "Voter name *");
        EditText father = field(fields, "Father name");
        EditText mother = field(fields, "Mother name");
        EditText address = field(fields, "Address");
        serial.setText(old.serialNo);
        name.setText(old.name);
        father.setText(old.fatherName);
        mother.setText(old.motherName);
        address.setText(old.address);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Edit imported voter")
                .setView(fields).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String cleanName = name.getText().toString().trim();
                    if (cleanName.isEmpty()) {
                        name.setError("Voter name is required.");
                        return;
                    }
                    importRows.set(index, new Voter("", serial.getText().toString().trim(), cleanName,
                            father.getText().toString().trim(), mother.getText().toString().trim(),
                            address.getText().toString().trim()));
                    dialog.dismiss();
                    onSaved.run();
                }));
        dialog.show();
    }

    private void importRows(AlertDialog dialog) {
        if (!"admin".equals(role)) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            showToast("Only an Admin can import voter records.");
            return;
        }
        if (supabase == null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            showToast("Supabase is not configured.");
            return;
        }
        List<Voter> snapshot = new ArrayList<>(importRows);
        io.execute(() -> {
            int imported = 0;
            try {
                for (int start = 0; start < snapshot.size(); start += IMPORT_BATCH_SIZE) {
                    int end = Math.min(start + IMPORT_BATCH_SIZE, snapshot.size());
                    supabase.importVoters(snapshot.subList(start, end), freshToken());
                    imported += end - start;
                }
                int finalImported = imported;
                mainHandler.post(() -> {
                    dialog.dismiss();
                    importRows.clear();
                    showToast(finalImported + " voters imported successfully.");
                    refreshVoters();
                });
            } catch (IOException | JSONException error) {
                int completed = imported;
                mainHandler.post(() -> {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    showToast("Import stopped after " + completed + " voters: " + error.getMessage());
                });
            }
        });
    }

    private void createCloudBackup() {
        if (!"admin".equals(role) || firebaseToken.isEmpty()) {
            showToast("Only an Admin can create a cloud backup.");
            return;
        }
        if (supabase == null) {
            showToast("Supabase URL and publishable key are required for backup.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Create cloud backup?")
                .setMessage("A private JSON snapshot of all voter rows will be added to Supabase Storage. Existing backups are kept.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Back up", (dialog, which) -> io.execute(() -> {
                    try {
                        String token = freshToken();
                        JSONArray rows = supabase.backupVoters(token);
                        JSONObject snapshot = new JSONObject();
                        snapshot.put("backup_at", System.currentTimeMillis());
                        snapshot.put("voters", rows);
                        String filename = "voters-" + System.currentTimeMillis() + ".json";
                        String uid = firebaseAuth.getCurrentUser().getUid();
                        supabase.uploadBackup(uid, filename,
                                snapshot.toString(2).getBytes(StandardCharsets.UTF_8), token);
                        mainHandler.post(() -> showToast(rows.length()
                                + " voter records backed up to private Supabase Storage."));
                    } catch (IOException | JSONException error) {
                        mainHandler.post(() -> showToast("Cloud backup failed: " + error.getMessage()));
                    }
                }))
                .show();
    }

    private void showVoterDetails(Voter voter) {
        String details = "ক্রমিক / Serial: " + voter.serialNo
                + "\nনাম / Name: " + voter.name
                + "\nপিতা / Father: " + voter.fatherName
                + "\nমাতা / Mother: " + voter.motherName
                + "\nঠিকানা / Address: " + voter.address;
        new AlertDialog.Builder(this).setTitle("Voter Details")
                .setMessage(details)
                .setNegativeButton("Close", null)
                .setNeutralButton("Create slip", (dialog, which) -> showSlip(voter))
                .setPositiveButton("Print", (dialog, which) -> printSlip(voter))
                .show();
    }

    private String slipText(Voter voter) {
        return "ভোটার তথ্য / VOTER SLIP\n"
                + "------------------------------\n"
                + "ক্রমিক / Serial: " + voter.serialNo + "\n"
                + "নাম / Name: " + voter.name + "\n"
                + "পিতা / Father: " + voter.fatherName + "\n"
                + "মাতা / Mother: " + voter.motherName + "\n"
                + "ঠিকানা / Address: " + voter.address + "\n"
                + "------------------------------\n";
    }

    private void showSlip(Voter voter) {
        new AlertDialog.Builder(this).setTitle("Single voter slip")
                .setMessage(slipText(voter))
                .setNegativeButton("Close", null)
                .setNeutralButton("Bluetooth", (dialog, which) -> printBluetooth(voter))
                .setPositiveButton("Print", (dialog, which) -> printSlip(voter))
                .show();
    }

    private void printSlip(Voter voter) {
        PrintManager printManager = (PrintManager) getSystemService(PRINT_SERVICE);
        WebView webView = new WebView(this);
        String html = "<html><meta charset=\"utf-8\"><body style=\"font-family:sans-serif\">"
                + "<h2>ভোটার তথ্য / Voter Slip</h2><hr><p>ক্রমিক / Serial: "
                + html(voter.serialNo) + "</p><p>নাম / Name: " + html(voter.name)
                + "</p><p>পিতা / Father: " + html(voter.fatherName)
                + "</p><p>মাতা / Mother: " + html(voter.motherName)
                + "</p><p>ঠিকানা / Address: " + html(voter.address) + "</p></body></html>";
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
        webView.setWebViewClient(new android.webkit.WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                printManager.print("Voter slip", view.createPrintDocumentAdapter("Voter slip"),
                        new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A5)
                                .setResolution(new android.print.PrintAttributes.Resolution(
                                        "vsm", "VSM", 300, 300))
                                .setMinMargins(PrintAttributes.Margins.NO_MARGINS).build());
            }
        });
    }

    private void openPrinterSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},
                    REQUEST_BLUETOOTH_PERMISSION);
            return;
        }
        BluetoothAdapter bluetooth = BluetoothAdapter.getDefaultAdapter();
        if (bluetooth == null) {
            showToast("This device does not support Bluetooth.");
            return;
        }
        if (!bluetooth.isEnabled()) {
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),
                    REQUEST_ENABLE_BLUETOOTH);
            return;
        }
        List<BluetoothDevice> devices = BluetoothPrinter.pairedPrinters();
        if (devices.isEmpty()) {
            showToast("Pair a Bluetooth printer in Android Settings first.");
            return;
        }
        String[] labels = new String[devices.size()];
        for (int i = 0; i < devices.size(); i++) {
            BluetoothDevice device = devices.get(i);
            labels[i] = device.getName() + " (" + device.getAddress() + ")";
        }
        new AlertDialog.Builder(this).setTitle("Select paired printer")
                .setSingleChoiceItems(labels, -1, (dialog, which) -> {
                    configuredPrinter = devices.get(which).getAddress();
                    getPreferences(MODE_PRIVATE).edit()
                            .putString("printer_address", configuredPrinter).apply();
                    dialog.dismiss();
                    showToast("Printer saved: " + labels[which]);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void printBluetooth(Voter voter) {
        if (configuredPrinter.isEmpty()) {
            showToast("Choose a paired printer in Bluetooth Printer Settings first.");
            openPrinterSettings();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},
                    REQUEST_BLUETOOTH_PERMISSION);
            return;
        }
        String slip = slipText(voter);
        io.execute(() -> {
            try {
                BluetoothPrinter.print(configuredPrinter, slip);
                mainHandler.post(() -> showToast("Slip sent to Bluetooth printer."));
            } catch (IOException error) {
                mainHandler.post(() -> showToast("Bluetooth print failed: " + error.getMessage()));
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_BLUETOOTH_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                openPrinterSettings();
            } else {
                showToast("Bluetooth permission is required to use a paired printer.");
            }
        }
    }

    private void showToast(String message) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        } else {
            mainHandler.post(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
        }
    }

    private String freshToken() throws IOException {
        FirebaseUser user = firebaseAuth == null ? null : firebaseAuth.getCurrentUser();
        if (user == null) {
            throw new IOException("Sign in again to access cloud data.");
        }
        try {
            return Tasks.await(user.getIdToken(false)).getToken();
        } catch (Exception error) {
            if (error instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IOException("Could not refresh Firebase authentication: " + error.getMessage(), error);
        }
    }

    private String html(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    private EditText field(LinearLayout container, String hint) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTextSize(16);
        input.setHint(hint);
        container.addView(input, matchWrap());
        return input;
    }

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        return button;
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
        private List<Voter> rows = new ArrayList<>();

        void setVoters(List<Voter> voters) {
            rows = new ArrayList<>(voters);
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Voter getItem(int position) {
            return rows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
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
            name.setTypeface(null, Typeface.BOLD);
            card.addView(name, matchWrap());
            TextView serial = new TextView(MainActivity.this);
            serial.setText("ক্রমিক / Serial: " + voter.serialNo);
            serial.setTextColor(0xFF52625A);
            card.addView(serial, matchWrap());
            TextView address = new TextView(MainActivity.this);
            address.setText(voter.address);
            address.setTextColor(0xFF52625A);
            card.addView(address, matchWrap());
            card.setOnClickListener(view -> showVoterDetails(voter));
            return card;
        }
    }
}
