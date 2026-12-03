package cl.inacap.riegoiot

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Patterns
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

/**
 * Pantalla de autenticación (correo + contraseña) con Firebase Authentication.
 * Seguridad aplicada:
 *  - La contraseña nunca se guarda en el teléfono ni en el código; Firebase la almacena con hash.
 *  - Validación de formato de correo y largo mínimo de contraseña (8).
 *  - Bloqueo temporal tras 3 intentos fallidos (control de acceso / anti fuerza bruta).
 *  - Mensaje de error genérico (no revela si el correo existe).
 *  - Comunicación solo por HTTPS/TLS (usesCleartextTraffic = false).
 */
class LoginActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()

    private lateinit var etEmail: EditText
    private lateinit var etPass: EditText
    private lateinit var btnIngresar: Button
    private lateinit var btnRegistrar: Button
    private lateinit var progress: ProgressBar
    private lateinit var tvMensaje: TextView

    private var intentosFallidos = 0
    private var bloqueadoHasta = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (auth.currentUser != null) {
            irAlPanel()
            return
        }

        setContentView(R.layout.activity_login)
        etEmail = findViewById(R.id.etEmail)
        etPass = findViewById(R.id.etPassword)
        btnIngresar = findViewById(R.id.btnIngresar)
        btnRegistrar = findViewById(R.id.btnRegistrar)
        progress = findViewById(R.id.progress)
        tvMensaje = findViewById(R.id.tvMensaje)

        btnIngresar.setOnClickListener { ingresar() }
        btnRegistrar.setOnClickListener { registrar() }
    }

    private fun validar(requiereLargo: Boolean): Pair<String, String>? {
        val email = etEmail.text.toString().trim()
        val pass = etPass.text.toString()
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.error = "Correo no válido"
            return null
        }
        if (pass.isEmpty() || (requiereLargo && pass.length < 8)) {
            etPass.error = if (requiereLargo) "Mínimo 8 caracteres" else "Ingresa tu contraseña"
            return null
        }
        return Pair(email, pass)
    }

    private fun estaBloqueado(): Boolean {
        val resto = bloqueadoHasta - SystemClock.elapsedRealtime()
        if (resto > 0) {
            mostrar("Demasiados intentos. Espera ${resto / 1000 + 1} s.")
            return true
        }
        return false
    }

    private fun ingresar() {
        if (estaBloqueado()) return
        val (email, pass) = validar(false) ?: return
        cargando(true)
        auth.signInWithEmailAndPassword(email, pass).addOnCompleteListener { t ->
            cargando(false)
            if (t.isSuccessful) {
                intentosFallidos = 0
                irAlPanel()
            } else {
                intentosFallidos++
                if (intentosFallidos >= 3) {
                    bloqueadoHasta = SystemClock.elapsedRealtime() + 30_000
                    intentosFallidos = 0
                    mostrar("3 intentos fallidos. Acceso bloqueado por 30 segundos.")
                } else {
                    mostrar("Credenciales inválidas.")
                }
            }
        }
    }

    private fun registrar() {
        if (estaBloqueado()) return
        val (email, pass) = validar(true) ?: return
        cargando(true)
        auth.createUserWithEmailAndPassword(email, pass).addOnCompleteListener { t ->
            cargando(false)
            if (t.isSuccessful) {
                Toast.makeText(this, "Cuenta creada", Toast.LENGTH_SHORT).show()
                irAlPanel()
            } else {
                mostrar("No se pudo crear la cuenta: ${t.exception?.localizedMessage ?: "error"}")
            }
        }
    }

    private fun cargando(si: Boolean) {
        progress.visibility = if (si) View.VISIBLE else View.GONE
        btnIngresar.isEnabled = !si
        btnRegistrar.isEnabled = !si
    }

    private fun mostrar(msg: String) {
        tvMensaje.text = msg
    }

    private fun irAlPanel() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
