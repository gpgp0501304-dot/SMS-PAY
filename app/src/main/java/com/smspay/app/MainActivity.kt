package com.smspay.app

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.setPadding
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val navy = Color.rgb(16, 26, 104)
    private val blue = Color.rgb(34, 65, 210)
    private val gold = Color.rgb(255, 205, 55)
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = navy
        window.navigationBarColor = navy
        try { FirebaseApp.initializeApp(this) } catch (_: Exception) { }
        showWelcome()
    }

    private fun base(title: String, subtitle: String? = null) {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22)
            setBackgroundColor(Color.rgb(245, 247, 255))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(18)
            setBackgroundColor(navy)
        }
        header.addView(label("SMS PAY", 30, Color.WHITE, true))
        if (subtitle != null) header.addView(label(subtitle, 13, Color.LTGRAY))
        root.addView(header, LinearLayout.LayoutParams(-1, 132))
        root.addView(label(title, 23, navy, true).apply { setPadding(0, 22, 0, 12) })
        val scroll = ScrollView(this).apply { addView(root) }
        setContentView(scroll)
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text; textSize = size.toFloat(); setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

    private fun field(hint: String, password: Boolean = false): EditText =
        EditText(this).apply {
            this.hint = hint; textSize = 16f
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
        root.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8; bottomMargin = 8 })
    }

    private fun showWelcome() {
        base("Welcome", "A simpler, smarter payment workspace")
        add(label("Secure access for users and administrators", 16, navy))
        add(button("USER LOGIN") { showLogin(false) })
        add(button("USER SIGNUP") { showSignup() })
        add(button("ADMIN LOGIN") { showLogin(true) })
        add(label("Wallet • Panels • Browser • Support • Tools", 13, Color.DKGRAY))
        if (auth.currentUser != null) showDashboard()
    }

    private fun showLogin(admin: Boolean) {
        base(if (admin) "Admin Login" else "User Login", "Sign in securely")
        val email = field("Email address")
        val pass = field("Password", true)
        add(email); add(pass)
        add(button("LOGIN") {
            auth.signInWithEmailAndPassword(email.text.toString().trim(), pass.text.toString())
                .addOnSuccessListener { user ->
                    if (admin) {
                        db.collection("admins").document(user.user!!.uid).get()
                            .addOnSuccessListener { doc ->
                                if (doc.getBoolean("active") == true) showDashboard()
                                else { auth.signOut(); toast("Admin access is not enabled for this account") }
                            }.addOnFailureListener { toast(it.message ?: "Admin check failed") }
                    } else showDashboard()
                }.addOnFailureListener { toast(it.message ?: "Login failed") }
        })
        add(button("BACK") { showWelcome() })
    }

    private fun showSignup() {
        base("Create Account", "Signup requests require admin approval")
        val name = field("Full name")
        val email = field("Email address")
        val pass = field("Password (minimum 6 characters)", true)
        add(name); add(email); add(pass)
        add(button("SUBMIT SIGNUP REQUEST") {
            val n = name.text.toString().trim()
            val e = email.text.toString().trim()
            val p = pass.text.toString()
            if (n.isBlank() || e.isBlank() || p.length < 6) { toast("Enter name, valid email and 6+ character password"); return@button }
            auth.createUserWithEmailAndPassword(e, p).addOnSuccessListener { result ->
                val uid = result.user!!.uid
                val data = hashMapOf("uid" to uid, "name" to n, "email" to e, "status" to "pending", "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
                db.collection("signupRequests").document(uid).set(data)
                    .addOnSuccessListener { auth.signOut(); toast("Request submitted. Wait for admin approval."); showWelcome() }
                    .addOnFailureListener { toast(it.message ?: "Request failed") }
            }.addOnFailureListener { toast(it.message ?: "Signup failed") }
        })
        add(button("BACK") { showWelcome() })
    }

    private fun showDashboard() {
        val user = auth.currentUser ?: run { showWelcome(); return }
        base("Dashboard", user.email ?: "Your SMS PAY account")
        add(label("Welcome to SMS PAY", 20, navy, true))
        val sections = listOf(
            "MY PAYMENTS" to "Manual add-money and withdrawal requests",
            "WALLET" to "Balance and USD / INR display",
            "PHONYVA PANEL" to "Open your configured website",
            "IG CREATE" to "Number tools and hide / restore controls",
            "MY PANEL" to "Saved panels and shortcuts",
            "BROWSER" to "Tabs, sessions and browsing controls",
            "SPREADSHEET" to "TXT / CSV tools",
            "ANNOUNCEMENTS" to "Public and account notices",
            "CONTACT ADMIN" to "Private support conversation",
            "FEATURES & ACCOUNT" to "Account and enabled tools"
        )
        sections.forEach { (name, desc) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(14)
                setBackgroundColor(Color.WHITE)
            }
            card.addView(label(name, 17, blue, true))
            card.addView(label(desc, 12, Color.DKGRAY))
            add(card)
        }
        add(button("ADMIN PANEL") {
            db.collection("admins").document(user.uid).get().addOnSuccessListener {
                if (it.getBoolean("active") == true) showAdminPanel() else toast("Admin access not enabled")
            }
        })
        add(button("LOGOUT") { auth.signOut(); showWelcome() })
    }

    private fun showAdminPanel() {
        base("Admin Panel", "Administrator tools")
        listOf("Signup approvals", "Users and permissions", "Wallet requests", "Announcements",
            "Website and panel settings", "Spreadsheet controls", "Support inbox", "Online users",
            "Feature access", "Audit and activity").forEach { add(label("• $it", 16, navy)) }
        add(button("BACK TO DASHBOARD") { showDashboard() })
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
