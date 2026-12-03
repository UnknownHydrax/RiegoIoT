package cl.inacap.riegoiot

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Panel principal. Funciona igual en 2 o más teléfonos al mismo tiempo:
 * todos leen/escriben el mismo nodo "riego" en Firebase (TLS), y el ESP32 lo sincroniza.
 *
 *  riego/sensor    <- ESP32 (temp, hum, estado LED, ts)       (solo lectura para la app)
 *  riego/historial <- ESP32 (lecturas guardadas)               (solo lectura para la app)
 *  riego/control   <- App   (auto, ledRojo, ledVerde, umbral)  (la app escribe, el ESP32 lee)
 */
class MainActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val raiz = FirebaseDatabase.getInstance().reference.child("riego")
    private val fmt = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault())

    private lateinit var tvUsuario: TextView
    private lateinit var tvTemp: TextView
    private lateinit var tvHum: TextView
    private lateinit var tvEstado: TextView
    private lateinit var tvUltima: TextView
    private lateinit var swAuto: SwitchCompat
    private lateinit var swRojo: SwitchCompat
    private lateinit var swVerde: SwitchCompat
    private lateinit var seekUmbral: SeekBar
    private lateinit var tvUmbral: TextView
    private lateinit var listHistorial: ListView
    private lateinit var btnSalir: Button

    private val historial = ArrayList<String>()
    private lateinit var adapter: ArrayAdapter<String>

    // Estado actual recibido
    private var autoCtl = true
    private var rojoCtl = false
    private var verdeCtl = false
    private var umbralCtl = 60
    private var rojoReal = false
    private var verdeReal = false
    private var ultimoTs = 0L
    private var actualizandoUI = false

    private val handler = Handler(Looper.getMainLooper())
    private val refrescoEstado = object : Runnable {
        override fun run() {
            pintarConexion()
            handler.postDelayed(this, 5000)
        }
    }

    private val lSensor = object : ValueEventListener {
        override fun onDataChange(s: DataSnapshot) {
            val t = s.child("temp").getValue(Double::class.java)
            val h = s.child("hum").getValue(Double::class.java)
            rojoReal = s.child("ledRojo").getValue(Boolean::class.java) ?: false
            verdeReal = s.child("ledVerde").getValue(Boolean::class.java) ?: false
            ultimoTs = s.child("ts").getValue(Long::class.java) ?: 0L
            tvTemp.text = if (t != null) String.format(Locale.US, "%.1f °C", t) else "-- °C"
            tvHum.text = if (h != null) String.format(Locale.US, "%.0f %%", h) else "-- %"
            pintarControles()
            pintarConexion()
        }
        override fun onCancelled(e: DatabaseError) {
            tvEstado.text = "Sin permisos o sin conexión: ${e.message}"
        }
    }

    private val lControl = object : ValueEventListener {
        override fun onDataChange(s: DataSnapshot) {
            autoCtl = s.child("auto").getValue(Boolean::class.java) ?: true
            rojoCtl = s.child("ledRojo").getValue(Boolean::class.java) ?: false
            verdeCtl = s.child("ledVerde").getValue(Boolean::class.java) ?: false
            umbralCtl = (s.child("umbral").getValue(Long::class.java) ?: 60L).toInt()
            pintarControles()
        }
        override fun onCancelled(e: DatabaseError) {}
    }

    private val lHistorial = object : ValueEventListener {
        override fun onDataChange(s: DataSnapshot) {
            val filas = s.children.mapNotNull { c ->
                val t = c.child("temp").getValue(Double::class.java)
                val h = c.child("hum").getValue(Double::class.java)
                val ts = c.child("ts").getValue(Long::class.java)
                if (t != null && h != null && ts != null) Triple(ts, t, h) else null
            }.sortedByDescending { it.first }
            historial.clear()
            for ((ts, t, h) in filas) {
                historial.add(
                    String.format(Locale.US, "%s   %.1f °C   %.0f %%", fmt.format(Date(ts)), t, h)
                )
            }
            adapter.notifyDataSetChanged()
        }
        override fun onCancelled(e: DatabaseError) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvUsuario = findViewById(R.id.tvUsuario)
        tvTemp = findViewById(R.id.tvTemp)
        tvHum = findViewById(R.id.tvHum)
        tvEstado = findViewById(R.id.tvEstado)
        tvUltima = findViewById(R.id.tvUltima)
        swAuto = findViewById(R.id.swAuto)
        swRojo = findViewById(R.id.swRojo)
        swVerde = findViewById(R.id.swVerde)
        seekUmbral = findViewById(R.id.seekUmbral)
        tvUmbral = findViewById(R.id.tvUmbral)
        listHistorial = findViewById(R.id.listHistorial)
        btnSalir = findViewById(R.id.btnSalir)

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, historial)
        listHistorial.adapter = adapter

        tvUsuario.text = auth.currentUser?.email ?: ""

        swAuto.setOnCheckedChangeListener { _, v ->
            if (!actualizandoUI) raiz.child("control/auto").setValue(v)
        }
        swRojo.setOnCheckedChangeListener { _, v ->
            if (!actualizandoUI) raiz.child("control/ledRojo").setValue(v)
        }
        swVerde.setOnCheckedChangeListener { _, v ->
            if (!actualizandoUI) raiz.child("control/ledVerde").setValue(v)
        }
        seekUmbral.max = 80   // 10..90 %
        seekUmbral.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                tvUmbral.text = "Umbral de sequedad: ${p + 10} %"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {
                raiz.child("control/umbral").setValue((sb?.progress ?: 50) + 10)
            }
        })

        btnSalir.setOnClickListener {
            auth.signOut()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    override fun onStart() {
        super.onStart()
        if (auth.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        raiz.child("sensor").addValueEventListener(lSensor)
        raiz.child("control").addValueEventListener(lControl)
        raiz.child("historial").orderByChild("ts").limitToLast(20).addValueEventListener(lHistorial)
        handler.post(refrescoEstado)
    }

    override fun onStop() {
        super.onStop()
        raiz.child("sensor").removeEventListener(lSensor)
        raiz.child("control").removeEventListener(lControl)
        raiz.child("historial").removeEventListener(lHistorial)
        handler.removeCallbacks(refrescoEstado)
    }

    private fun pintarControles() {
        actualizandoUI = true
        swAuto.isChecked = autoCtl
        // En modo automático se muestra el estado real que reporta el ESP32 y se bloquea el manual.
        swRojo.isChecked = if (autoCtl) rojoReal else rojoCtl
        swVerde.isChecked = if (autoCtl) verdeReal else verdeCtl
        swRojo.isEnabled = !autoCtl
        swVerde.isEnabled = !autoCtl
        seekUmbral.progress = (umbralCtl - 10).coerceIn(0, 80)
        tvUmbral.text = "Umbral de sequedad: $umbralCtl %"
        actualizandoUI = false
    }

    private fun pintarConexion() {
        if (ultimoTs == 0L) {
            tvEstado.text = "Esperando datos del ESP32..."
            tvUltima.text = ""
            return
        }
        val edad = System.currentTimeMillis() - ultimoTs
        val enLinea = edad < 30_000
        tvEstado.text = if (enLinea) "ESP32 en línea" else "ESP32 sin conexión"
        tvUltima.text = "Última lectura: ${fmt.format(Date(ultimoTs))}"
    }
}
