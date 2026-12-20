package com.smspay.app

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class MainActivity : AppCompatActivity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val navy = Color.rgb(16, 26, 104)
    private val blue = Color.rgb(45, 77, 215)
    private val gold = Color.rgb(255, 205, 55)
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep Android status and navigation bars visible on every screen.
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        window.decorView.systemUiVisibility = 0
        FirebaseApp.initializeApp(this)
        if (auth.currentUser == null) showWelcome() else routeSignedInUser()
    }

    private fun base(title: String, subtitle: String? = null) {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 16, 22, 24)
            setBackgroundColor(Color.rgb(245, 247, 255))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(18, 12, 18, 12)
            setBackgroundColor(navy)
        }
        header.addView(label("SMS PAY", 29, Color.WHITE, true))
        if (subtitle != null) header.addView(label(subtitle, 13, Color.LTGRAY))
        root.addView(header, LinearLayout.LayoutParams(-1, 112))
        root.addView(label(title, 23, navy, true).apply { setPadding(0, 20, 0, 12) })
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(root) }
        setContentView(scroll)
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

    private fun field(hint: String, password: Boolean = false): EditText =
        EditText(this).apply {
            this.hint = hint
            textSize = 16f
            if (password) inputType = 129
            setSingleLine(true)
        }

    private fun button(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        setTextColor(navy)
        setBackgroundTintList(android.content.res.ColorStateList.valueOf(gold))
        setOnClickListener { action() }
    }

    private fun add(view: View) {
        root.addView(view, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = 7
            bottomMargin = 7
        })
    }

    private fun showWelcome() {
        base("Welcome", "Your secure payment workspace")
        add(label("One app • User and Admin access", 16, navy, true))
        add(button("USER LOGIN") { showLogin(false) })
        add(button("USER SIGNUP") { showSignup() })
        add(button("ADMIN LOGIN") { showLogin(true) })
        add(label("Wallet • Panels • Browser • Support • Tools", 13, Color.DKGRAY))
    }

    private fun showLogin(admin: Boolean) {
        base(if (admin) "Admin Login" else "User Login", "Sign in with your registered email")
        val email = field("Email address")
        val pass = field("Password", true)
        add(email); add(pass)
        add(button("LOGIN") {
            val e = email.text.toString().trim()
            val p = pass.text.toString()
            if (e.isBlank() || p.isBlank()) { toast("Enter email and password"); return@button }
            auth.signInWithEmailAndPassword(e, p).addOnSuccessListener { result ->
                val uid = result.user?.uid ?: return@addOnSuccessListener
                if (admin) {
                    db.collection("admins").document(uid).get()
                        .addOnSuccessListener { doc ->
                            if (doc.getBoolean("active") == true) showAdminPanel()
                            else { auth.signOut(); toast("This account is not an active admin") }
                        }.addOnFailureListener { auth.signOut(); toast(it.message ?: "Admin check failed") }
                } else {
                    db.collection("users").document(uid).get()
                        .addOnSuccessListener { doc ->
                            if (doc.getString("status") == "approved") showDashboard()
                            else {
                                auth.signOut()
                                val status = doc.getString("status") ?: "pending"
                                toast(if (status == "pending") "Your signup is awaiting admin approval" else "Account is not approved")
                            }
                        }.addOnFailureListener { auth.signOut(); toast("Account record not found. Submit signup first.") }
                }
            }.addOnFailureListener { toast(it.message ?: "Login failed") }
        })
        add(button("BACK") { showWelcome() })
    }

    private fun showSignup() {
        base("Create User Account", "Every new account requires admin approval")
        val name = field("Full name")
        val email = field("Email address")
        val pass = field("Password (minimum 6 characters)", true)
        add(name); add(email); add(pass)
        add(button("SUBMIT SIGNUP REQUEST") {
            val n = name.text.toString().trim()
            val e = email.text.toString().trim()
            val p = pass.text.toString()
            if (n.isBlank() || !android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches() || p.length < 6) {
                toast("Enter a name, valid email and password with 6+ characters")
                return@button
            }
            auth.createUserWithEmailAndPassword(e, p).addOnSuccessListener { result ->
                val uid = result.user?.uid ?: return@addOnSuccessListener
                val data = hashMapOf(
                    "uid" to uid, "name" to n, "email" to e,
                    "status" to "pending", "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection("signupRequests").document(uid).set(data)
                    .addOnSuccessListener {
                        auth.signOut()
                        toast("Signup request sent. Wait for admin approval.")
                        showWelcome()
                    }.addOnFailureListener {
                        auth.signOut()
                        toast("Could not save request: ${it.message}")
                    }
            }.addOnFailureListener { toast(it.message ?: "Signup failed") }
        })
        add(button("BACK") { showWelcome() })
    }

    private fun routeSignedInUser() {
        val uid = auth.currentUser?.uid ?: run { showWelcome(); return }
        db.collection("admins").document(uid).get().addOnSuccessListener { admin ->
            if (admin.getBoolean("active") == true) showAdminPanel()
            else db.collection("users").document(uid).get().addOnSuccessListener { user ->
                if (user.getString("status") == "approved") showDashboard()
                else { auth.signOut(); showWelcome() }
            }.addOnFailureListener { auth.signOut(); showWelcome() }
        }.addOnFailureListener { auth.signOut(); showWelcome() }
    }

    private fun showDashboard() {
        val user = auth.currentUser ?: run { showWelcome(); return }
        base("Dashboard", user.email ?: "Your SMS PAY account")
        add(label("Welcome to SMS PAY", 20, navy, true))
        db.collection("wallets").document(user.uid).addSnapshotListener(this) { doc, _ ->
            if (doc != null && !isFinishing) {
                val amount = doc.getDouble("balance") ?: 0.0
                val currency = doc.getString("currency") ?: "USD"
                // Keep the dashboard live without rebuilding the screen.
                root.findViewWithTag<TextView>("wallet_balance")?.text =
                    String.format(java.util.Locale.US, "%s %.2f", currency, amount)
            }
        }
        val balance = label("Loading wallet…", 25, blue, true).apply { tag = "wallet_balance" }
        add(balance)
        add(button("MY PAYMENTS") { showMyPayments() })
        add(button("REQUEST ADD MONEY") { createPaymentRequest("add") })
        add(button("REQUEST WITHDRAWAL") { createPaymentRequest("withdraw") })
        add(button("MY PAYMENT HISTORY") { showPaymentHistory() })
        add(button("PHONYVA PANEL") { showWebPanel("Phonyva Panel", null) })
        add(button("IG CREATE") { showFeatureInfo("IG CREATE", "Number hide and restore controls will be connected here.") })
        add(button("MY PANEL") { showPanels() })
        add(button("IN-APP BROWSER") { showWebPanel("Browser", null) })
        add(button("SPREADSHEET / TXT / CSV") { showFeatureInfo("Spreadsheet tools", "Local TXT/CSV import, export and search tools are being added.") })
        add(button("ANNOUNCEMENTS") { showAnnouncements() })
        add(button("CONTACT ADMIN") { showSupport() })
        add(button("FEATURES & ACCOUNT") { showFeatureInfo("Account", "Your account and enabled feature settings.") })
        add(button("ADMIN LOGIN") { showLogin(true) })
        add(button("LOGOUT") { auth.signOut(); showWelcome() })
    }

    private fun createPaymentRequest(type: String) {
        val user = auth.currentUser ?: return
        val amountInput = field("Amount (numbers only)")
        val noteInput = field("Payment note / reference (optional)")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 12, 24, 12) }
        box.addView(amountInput); box.addView(noteInput)
        AlertDialog.Builder(this).setTitle(if (type == "add") "Add-money request" else "Withdrawal request")
            .setView(box).setNegativeButton("Cancel", null)
            .setPositiveButton("Submit") { _, _ ->
                val amount = amountInput.text.toString().toDoubleOrNull()
                if (amount == null || amount <= 0) { toast("Enter a valid amount"); return@setPositiveButton }
                val data = hashMapOf(
                    "uid" to user.uid, "email" to user.email, "type" to type,
                    "amount" to amount, "note" to noteInput.text.toString().trim(),
                    "status" to "pending", "createdAt" to FieldValue.serverTimestamp()
                )
                db.collection("paymentRequests").add(data)
                    .addOnSuccessListener { toast("Request submitted for admin review") }
                    .addOnFailureListener { toast(it.message ?: "Request failed") }
            }.show()
    }

    private fun showMyPayments() = showPaymentHistory()

    private fun showPaymentHistory() {
        val uid = auth.currentUser?.uid ?: return
        base("My Payment History", "Requests and their current status")
        db.collection("paymentRequests").whereEqualTo("uid", uid).get()
            .addOnSuccessListener { rows ->
                if (rows.isEmpty) add(label("No payment requests yet", 15, Color.DKGRAY))
                rows.documents.forEach { d ->
                    add(label("${d.getString("type")?.uppercase()} • ${d.getDouble("amount") ?: 0.0} • ${d.getString("status")}", 15, navy))
                }
            }.addOnFailureListener { toast(it.message ?: "Could not load history") }
        add(button("BACK") { showDashboard() })
    }

    private fun showAdminPanel() {
        base("Admin Panel", "Secure administrator workspace")
        add(button("SIGNUP APPROVALS") { showSignupApprovals() })
        add(button("PAYMENT REQUESTS") { showAdminPaymentRequests() })
        add(button("ADD / MANAGE ADMIN") { showAdminManagement() })
        add(button("USER MANAGEMENT") { showFeatureInfo("User management", "Approved accounts and account controls.") })
        add(button("ANNOUNCEMENTS") { createAnnouncement() })
        add(button("WEBSITE / PANEL SETTINGS") { showFeatureInfo("Panel settings", "Admin-configured panel URLs and per-user access.") })
        add(button("SUPPORT INBOX") { showFeatureInfo("Support inbox", "User support conversations.") })
        add(button("SPREADSHEET CONTROLS") { showFeatureInfo("Spreadsheet controls", "Import/export permissions and filters.") })
        add(button("FEATURE ACCESS") { showFeatureInfo("Feature access", "Per-user feature permissions.") })
        add(button("BACK TO USER DASHBOARD") { showDashboard() })
        add(button("LOGOUT") { auth.signOut(); showWelcome() })
    }

    private fun showSignupApprovals() {
        base("Signup Approvals", "Approve or reject pending user accounts")
        db.collection("signupRequests").whereEqualTo("status", "pending").get()
            .addOnSuccessListener { rows ->
                if (rows.isEmpty) add(label("No pending signup requests", 15, Color.DKGRAY))
                rows.documents.forEach { d ->
                    val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(10, 8, 10, 8); setBackgroundColor(Color.WHITE) }
                    card.addView(label("${d.getString("name")}\n${d.getString("email")}", 15, navy, true))
                    card.addView(button("APPROVE") { approveUser(d.id, d.getString("name") ?: "", d.getString("email") ?: "") })
                    card.addView(button("REJECT") {
                        d.reference.update("status", "rejected", "reviewedAt", FieldValue.serverTimestamp())
                            .addOnSuccessListener { toast("Signup rejected"); showSignupApprovals() }
                            .addOnFailureListener { toast(it.message ?: "Reject failed") }
                    })
                    add(card)
                }
            }.addOnFailureListener { toast(it.message ?: "Could not load requests") }
        add(button("BACK") { showAdminPanel() })
    }

    private fun approveUser(uid: String, name: String, email: String) {
        val profile = hashMapOf("uid" to uid, "name" to name, "email" to email, "role" to "user", "status" to "approved", "approvedAt" to FieldValue.serverTimestamp())
        val wallet = hashMapOf("uid" to uid, "balance" to 0.0, "currency" to "USD", "updatedAt" to FieldValue.serverTimestamp())
        db.collection("users").document(uid).set(profile)
            .continueWithTask { db.collection("wallets").document(uid).set(wallet) }
            .continueWithTask { db.collection("signupRequests").document(uid).update("status", "approved", "reviewedAt", FieldValue.serverTimestamp()) }
            .addOnSuccessListener { toast("User approved and wallet created"); showSignupApprovals() }
            .addOnFailureListener { toast(it.message ?: "Approval failed") }
    }

    private fun showAdminPaymentRequests() {
        base("Payment Requests", "Review pending add-money and withdrawal requests")
        db.collection("paymentRequests").whereEqualTo("status", "pending").get()
            .addOnSuccessListener { rows ->
                if (rows.isEmpty) add(label("No pending payment requests", 15, Color.DKGRAY))
                rows.documents.forEach { d ->
                    val uid = d.getString("uid") ?: return@forEach
                    val amount = d.getDouble("amount") ?: 0.0
                    val type = d.getString("type") ?: "add"
                    val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(10, 8, 10, 8); setBackgroundColor(Color.WHITE) }
                    card.addView(label("${d.getString("email")}\n${type.uppercase()} • ${amount} • ${d.getString("note") ?: ""}", 14, navy))
                    card.addView(button("APPROVE") { processPaymentRequest(d.id, uid, type, amount) })
                    card.addView(button("REJECT") {
                        d.reference.update("status", "rejected", "reviewedAt", FieldValue.serverTimestamp())
                            .addOnSuccessListener { toast("Request rejected"); showAdminPaymentRequests() }
                            .addOnFailureListener { toast(it.message ?: "Reject failed") }
                    })
                    add(card)
                }
            }.addOnFailureListener { toast(it.message ?: "Could not load payment requests") }
        add(button("BACK") { showAdminPanel() })
    }

    private fun processPaymentRequest(requestId: String, uid: String, type: String, amount: Double) {
        val requestRef = db.collection("paymentRequests").document(requestId)
        val walletRef = db.collection("wallets").document(uid)
        db.runTransaction { tx ->
            val req = tx.get(requestRef)
            val wallet = tx.get(walletRef)
            if (req.getString("status") != "pending") throw IllegalStateException("This request was already processed")
            val balance = wallet.getDouble("balance") ?: 0.0
            if (type == "withdraw" && balance < amount) throw IllegalStateException("Insufficient wallet balance")
            val newBalance = if (type == "add") balance + amount else balance - amount
            tx.update(walletRef, mapOf("balance" to newBalance, "updatedAt" to FieldValue.serverTimestamp()))
            tx.update(requestRef, mapOf("status" to "approved", "reviewedAt" to FieldValue.serverTimestamp(), "processedAmount" to amount))
            null
        }.addOnSuccessListener { toast("Payment request approved"); showAdminPaymentRequests() }
            .addOnFailureListener { toast(it.message ?: "Could not approve request") }
    }

    private fun showAdminManagement() {
        base("Admin Management", "Only an active admin can grant admin access")
        val uid = field("Existing Firebase Auth user UID")
        add(label("Create the account first in Firebase Authentication, then enter its UID here.", 13, Color.DKGRAY))
        add(uid)
        add(button("GRANT ADMIN ACCESS") {
            val id = uid.text.toString().trim()
            if (id.isBlank()) { toast("Enter the user's Firebase UID"); return@button }
            db.collection("admins").document(id).set(mapOf("active" to true, "grantedBy" to auth.currentUser?.uid, "createdAt" to FieldValue.serverTimestamp()), SetOptions.merge())
                .addOnSuccessListener { toast("Admin access granted") }
                .addOnFailureListener { toast(it.message ?: "Could not grant admin access") }
        })
        add(button("BACK") { showAdminPanel() })
    }

    private fun createAnnouncement() {
        val title = field("Announcement title")
        val message = EditText(this).apply { hint = "Announcement message"; minLines = 3 }
        val target = field("Target user UID (leave blank for everyone)")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(message); addView(target) }
        AlertDialog.Builder(this).setTitle("New announcement").setView(box).setNegativeButton("Cancel", null)
            .setPositiveButton("Publish") { _, _ ->
                val t = title.text.toString().trim()
                val m = message.text.toString().trim()
                if (t.isBlank() || m.isBlank()) { toast("Enter title and message"); return@setPositiveButton }
                db.collection("announcements").add(mapOf("title" to t, "message" to m, "targetUid" to target.text.toString().trim().ifBlank { null }, "createdAt" to FieldValue.serverTimestamp(), "active" to true))
                    .addOnSuccessListener { toast("Announcement published") }
                    .addOnFailureListener { toast(it.message ?: "Publish failed") }
            }.show()
    }

    private fun showAnnouncements() {
        base("Announcements", "Updates from SMS PAY admin")
        db.collection("announcements").get().addOnSuccessListener { rows ->
            val uid = auth.currentUser?.uid
            val visible = rows.documents.filter { it.getString("targetUid").isNullOrBlank() || it.getString("targetUid") == uid }
            if (visible.isEmpty()) add(label("No announcements", 15, Color.DKGRAY))
            visible.forEach { add(label("${it.getString("title")}\n${it.getString("message")}", 15, navy)) }
        }.addOnFailureListener { toast(it.message ?: "Could not load announcements") }
        add(button("BACK") { showDashboard() })
    }

    private fun showPanels() = showFeatureInfo("My Panel", "Your saved panel shortcuts and admin-configured websites.")
    private fun showSupport() = showFeatureInfo("Contact Admin", "Private user-to-admin support chat.")
    private fun showWebPanel(title: String, url: String?) = showFeatureInfo(title, "The WebView panel and tab/session controls are part of the next implementation stage.")
    private fun showFeatureInfo(title: String, message: String) {
        base(title, "SMS PAY")
        add(label(message, 16, navy))
        add(button("BACK") { if (auth.currentUser == null) showWelcome() else showDashboard() })
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
