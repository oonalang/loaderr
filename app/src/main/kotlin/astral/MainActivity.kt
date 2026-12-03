package astral.loader

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Animatable
import android.net.Uri
import android.util.Log
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import com.google.android.material.button.MaterialButton

class MainActivity : AppCompatActivity() {

    private companion object {
        const val SERVER_LIST_URL = EthnirPanel.CATALOG
        const val PANEL_URL = EthnirPanel.CONNECT
        const val STORE_URL = "https://ethnir-storefront.vercel.app/#home"
        const val SHOP_URL = "https://shaistore.vercel.app"
        const val LIBRARY_FILE_NAME = "libexternal.so"
    }

    init {


        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
    }

    private lateinit var licenseKeyInput: TextInputEditText
    private lateinit var licenseKeyInputLayout: TextInputLayout
    private lateinit var loginButton: Button
    private lateinit var librarySpinner: Spinner
    private lateinit var delaySpinner: Spinner
    private lateinit var methodSpinner: Spinner
    private lateinit var loaderPreferences: LoaderPreferences
    private lateinit var progressBar: ProgressBar
    private lateinit var radioGroup: android.widget.RadioGroup
    private lateinit var radioAuto: android.widget.RadioButton
    private lateinit var radioManual: android.widget.RadioButton
    private lateinit var rootStatusView: TextView
    private lateinit var appBanner: ImageView
    private lateinit var mainScroll: ScrollView
    private lateinit var libraryDrawer: View
    private lateinit var drawerScrim: View
    private lateinit var librarySearch: EditText
    private lateinit var libraryList: LinearLayout
    private lateinit var libraryCount: TextView
    private lateinit var rememberKeyCheck: CheckBox
    private lateinit var keyFingerprint: TextView
    private lateinit var delayAdapter: SimpleSpinnerAdapter
    private lateinit var methodAdapter: SimpleSpinnerAdapter

    private val commandRunner = CommandRunner()
    private val catalogClient = LibraryCatalogClient(SERVER_LIST_URL)
    private val sounds by lazy { ShaiSounds(this) }
    private val licenseValidator by lazy { PanelLicenseValidator(contentResolver) }
    private val assetExtractor by lazy { AssetExtractor(assets, cacheDir) }
    private var isReadyToLaunch: Boolean = false
    private var hasLaunchedGame = false
    private var remoteLibrarySize: Int = 0
    private var selectedLibrary = SelectedLibrary()
    private var delaySeconds: Int = 0
    private var injectionMethod: String = "1"
    private var showTestLibraries = false
    private val allLibraries = mutableListOf<JSONObject>()
    private val filteredLibraries = mutableListOf<JSONObject>()
    private var isDrawerOpen = false
    private lateinit var backdrop: LoaderBackdropView
    private lateinit var libraryCardSurface: PhaseSurfaceDrawable
    private lateinit var primarySurface: PhaseSurfaceDrawable
    private lateinit var successSurface: PhaseSurfaceDrawable
    private lateinit var settingsSurface: PhaseSurfaceDrawable
    private lateinit var drawerSurface: PhaseSurfaceDrawable
    private lateinit var drawerSearchSurface: PhaseSurfaceDrawable
    private lateinit var delaySurface: PhaseSurfaceDrawable
    private lateinit var methodSurface: PhaseSurfaceDrawable
    private lateinit var fieldSurface: SketchFieldDrawable
    private lateinit var modeSurface: PhaseSurfaceDrawable
    private lateinit var heroIllustration: ShaiIllustrationView
    private lateinit var headlineView: RotatingHeadlineView
    private var phaseProgress = 0f
    private var phaseTarget = 0f
    private var phaseAnimator: ValueAnimator? = null
    private var authenticatedLibrary: String? = null
    private var licenseVerified = false
    private val greetingClock by lazy { GreetingClock(this, { tv(R.id.hero_greeting).text = it }) }
    private var redeemedGame: String? = null
    private var redeemedKey: String? = null
    private var isPreparingLibrary = false
    private var lastDisplayedSignedIn: Boolean? = null
    private var lastHandStyle: Boolean? = null
    private var lastCourtToggle: Boolean? = null
    private var lastPillKey: String? = null
    private var pendingRememberedKey: String? = null
    private var autoLoginStarted = false
    private var restoredFromState = false
    private var redemptionInFlight = false
    private var catalogLoading = false
    private var lastRevision = ""
    private var refreshInFlight = false
    private var catalogPoll: kotlinx.coroutines.Job? = null
    private var notebookFraction = 0f
    private var themeAnimator: ValueAnimator? = null
    private var themeDialog: ClayChoiceDialog? = null
    private val materialProgress: Float get() = phaseProgress * (1f - notebookFraction)
    private lateinit var errorMotion: MotionValue


    private fun playTap() {
        val cue = when {
            !licenseVerified -> ShaiSounds.Cue.TAP
            loaderPreferences.getTheme() == "notebook" -> ShaiSounds.Cue.WRITE
            loaderPreferences.getTheme() == "midnight" -> ShaiSounds.Cue.DIGITAL
            else -> ShaiSounds.Cue.CLAY_TAP
        }
        sounds.play(cue)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        restoredFromState = savedInstanceState != null
        super.onCreate(null)
        setContentView(R.layout.activity_main)
        applyWindowInsets()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isDrawerOpen) {
                    setLibraryDrawerOpen(false)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()


                    isEnabled = true
                }
            }
        })

        mainScroll = findViewById(R.id.main_scroll)
        libraryDrawer = findViewById(R.id.library_drawer)
        drawerScrim = findViewById(R.id.drawer_scrim)
        librarySearch = findViewById(R.id.library_search)
        libraryList = findViewById(R.id.library_list)
        libraryCount = findViewById(R.id.library_count)

        val appCacheDir = cacheDir.absolutePath
        val outputFile = File(appCacheDir, LIBRARY_FILE_NAME)
        if (outputFile.exists()) {
            outputFile.delete()
        }

        val versionCode = getAppVersionCode()

        progressBar = findViewById(R.id.progressBar)

        librarySpinner = findViewById(R.id.my_spinner)
        delaySpinner = findViewById(R.id.delay_spinner)
        methodSpinner = findViewById(R.id.method_spinner)
        licenseKeyInput = findViewById(R.id.input_key)
        licenseKeyInputLayout = findViewById(R.id.input_layout)
        loginButton = findViewById(R.id.login_button)
        radioGroup = findViewById(R.id.radioGroup)
        radioAuto = findViewById(R.id.radio_auto)
        radioManual = findViewById(R.id.radio_manual)
        rootStatusView = findViewById(R.id.root_status)
        appBanner = findViewById(R.id.app_banner)
        rememberKeyCheck = findViewById(R.id.remember_key)
        keyFingerprint = findViewById(R.id.key_fingerprint)
        Glide.with(this)
            .load(R.drawable.shai_mark)
            .centerCrop()
            .into(appBanner)

        loaderPreferences = LoaderPreferences(this)
        ShaiPalette.night = if (loaderPreferences.getTheme() == "midnight") 1f else 0f
        notebookFraction = if (loaderPreferences.getTheme() == "notebook") 1f else 0f
        setupRememberedKey()
        setupVisuals()
        setupLibraryDrawer()
        errorMotion = MotionValue(findViewById(R.id.key_field), 0f) { fieldSurface.errorProgress = it }
        findViewById<View>(R.id.theme_button).setOnClickListener {
            playTap()
            showThemePicker()
        }
        heroIllustration.setOnClickListener {
            val reaction = if (licenseVerified) ShaiIllustrationView.Reaction.HAPPY else ShaiIllustrationView.Reaction.CRY
            heroIllustration.react(reaction)
            sounds.play(if (licenseVerified) ShaiSounds.Cue.HAPPY else ShaiSounds.Cue.CRY)
        }
        listOf(delaySpinner, methodSpinner).forEach { (it as ClaySpinner).onChoice = { playTap() } }

        val savedMode = loaderPreferences.getMode()
        if (savedMode == "auto") {
            radioAuto.isChecked = true
        } else {
            radioManual.isChecked = true
        }

        setupDelaySpinner()
        setupMethodSpinner()
        if (resources.configuration.fontScale >= 1.3f || resources.configuration.screenWidthDp < 350) {
            findViewById<LinearLayout>(R.id.options_fields).orientation = LinearLayout.VERTICAL
            listOf(R.id.method_field, R.id.delay_field).forEach { id ->
                findViewById<View>(id).layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            }
            findViewById<View>(R.id.options_gap).layoutParams = LinearLayout.LayoutParams(1, (12 * resources.displayMetrics.density).toInt())
        }


        val savedDelay = loaderPreferences.getDelaySeconds()
        val savedMethod = loaderPreferences.getInjectionMethod()

        delaySpinner.setSelection(savedDelay)
        methodSpinner.setSelection(when (savedMethod) {
            "1" -> 0
            "2" -> 1
            "3" -> 2
            else -> 0
        })

        delaySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                delaySeconds = position
                loaderPreferences.saveDelaySeconds(position)
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        methodSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                injectionMethod = when (position) {
                    0 -> "1"
                    1 -> "2"
                    2 -> "3"
                    else -> "1"
                }
                loaderPreferences.saveInjectionMethod(injectionMethod)
            }
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }

        radioGroup.setOnCheckedChangeListener { _, checkedId ->
            loaderPreferences.saveMode(if (checkedId == R.id.radio_auto) "auto" else "manual")
            updateModeSegments()
            playTap()
        }
        updateModeSegments()

        findViewById<View>(R.id.library_card).setOnClickListener {
            playTap()
            setLibraryDrawerOpen(true)
        }
        findViewById<View>(R.id.about_button).setOnClickListener {
            playTap()
            AboutDialog(this, licenseVerified, sounds).show()
        }
        findViewById<View>(R.id.change_key_link).setOnClickListener {
            if (isPreparingLibrary) {
                showToast("Library preparation is still running.")
            } else {
                playTap()
                setLibraryDrawerOpen(false)
                clearAuthenticatedPhase()
                licenseKeyInput.text?.clear()
                clearKeyError()
                forgetRememberedKey()
                revealKeyEntry()
            }
        }

        licenseKeyInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE && !licenseVerified) {
                loginButton.performClick()
                true
            } else {
                false
            }
        }
        installPressFeedback(
            findViewById(R.id.login_button),
            findViewById(R.id.library_card),
            findViewById(R.id.about_button),
            findViewById(R.id.change_key_link),
            findViewById(R.id.drawer_close),
            findViewById(R.id.drawer_about),
            findViewById(R.id.hero_headline)
        )

        loginButton.setOnClickListener {
            sounds.play(if (licenseVerified) ShaiSounds.Cue.CLAY_TAP else ShaiSounds.Cue.PAPER)
            if (licenseVerified) {
                if (isPreparingLibrary) {
                    showToast("Preparing your library…")
                } else if (isReadyToLaunch) {
                    launchVerifiedGame()
                } else if (selectedLibrary.name.isBlank() || selectedLibrary.type != redeemedGame) {
                    showToast("Choose a library for your redeemed key")
                    setSuccessDetail("Choose a library from the list, then tap Prepare library.")
                    loginButton.text = "Choose library"
                    loginButton.isEnabled = true
                    setLibraryDrawerOpen(true)
                } else {
                    setSuccessDetail("Verifying ${selectedLibrary.name}…")
                    verifySelectedLibraryAndDownload()
                }
            } else {
                beginLicenseRedemption()
            }
        }

        appBanner.setOnLongClickListener {

            if (ValueAnimator.areAnimatorsEnabled()) {
                InteractionMotion.rest(appBanner, 1f)
                appBanner.animate().cancel()
                appBanner.animate().alpha(.7f)
                    .setDuration(90L)
                    .setInterpolator(ShaiMotion.easeOut)
                    .withEndAction {
                        appBanner.animate().alpha(1f)
                            .setDuration(260L)
                            .setInterpolator(ShaiMotion.easeOut)
                            .start()
                    }
                    .start()
            }

            filterLibraries(!showTestLibraries)

            val message = if (showTestLibraries) {
                "Test libraries shown"
            } else {
                "Test libraries hidden"
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

            true
        }

        playEntranceMotion()
        loadLibraryCatalog()
        updateRootStatus()
    }


    private fun applyWindowInsets() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val content = findViewById<View>(R.id.main_content)
        val start = content.paddingStart
        val top = content.paddingTop
        val end = content.paddingEnd
        val bottom = content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main_scroll)) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            content.setPadding(start + bars.left, top + bars.top, end + bars.right, bottom + maxOf(bars.bottom, ime))
            if (ime > 0 && ::licenseKeyInput.isInitialized && licenseKeyInput.hasFocus()) {
                val field = findViewById<View>(R.id.key_field)
                field.post {
                    mainScroll.smoothScrollTo(
                        0,
                        (field.top - 24 * resources.displayMetrics.density).toInt().coerceAtLeast(0)
                    )
                }
            }
            insets
        }
        val drawerContent = findViewById<View>(R.id.drawer_content)
        val drawerLeft = drawerContent.paddingLeft
        val drawerRight = drawerContent.paddingRight
        val drawerTop = drawerContent.paddingTop
        val drawerBottom = drawerContent.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.library_drawer)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            drawerContent.setPadding(drawerLeft + bars.left, drawerTop + bars.top,
                drawerRight + bars.right, drawerBottom + maxOf(bars.bottom, ime))
            insets
        }
        ViewCompat.requestApplyInsets(content)
    }

    private fun playEntranceMotion() {
        val content = findViewById<View>(R.id.main_content)
        if (!ValueAnimator.areAnimatorsEnabled()) { heroIllustration.completeReveal(); return }
        heroIllustration.playReveal()
        InteractionMotion.reveal(content)
    }

    private fun installPressFeedback(vararg views: View) {
        views.forEach { InteractionMotion.press(it) }
    }

    private fun setupRememberedKey() {

        rememberKeyCheck.buttonTintList = null
        val remembered = loaderPreferences.getRememberedKey()
        rememberKeyCheck.isChecked = !remembered.isNullOrBlank()
        if (!remembered.isNullOrBlank()) {
            licenseKeyInput.setText(remembered)
            pendingRememberedKey = remembered
        }
        rememberKeyCheck.setOnCheckedChangeListener { _, isChecked ->
            sounds.play(ShaiSounds.Cue.CHECK)
            if (isChecked) {
                val key = licenseKeyInput.text?.toString()?.trim().orEmpty()
                if (key.isNotBlank()) {
                    loaderPreferences.saveRememberedKey(key)
                    pendingRememberedKey = key
                }
            } else {
                loaderPreferences.setRememberKeyEnabled(false)
                pendingRememberedKey = null
            }
        }
        licenseKeyInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (count > 0 && licenseKeyInput.hasFocus() && !licenseVerified) {
                    sounds.play(ShaiSounds.Cue.WRITE)
                }
                if (rememberKeyCheck.isChecked) {
                    val key = s?.toString()?.trim().orEmpty()
                    if (key.isNotBlank()) loaderPreferences.saveRememberedKey(key)
                }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }


    private fun maybeAutoLogin() {
        if (autoLoginStarted || restoredFromState || licenseVerified) return
        val key = pendingRememberedKey?.trim().orEmpty()
        if (key.isBlank() || !loaderPreferences.isRememberKeyEnabled()) return
        autoLoginStarted = true
        licenseKeyInput.setText(key)
        findViewById<TextView>(R.id.hero_caption).text = "Remembered key. Checking it with the panel…"
        loginButton.postDelayed({
            val current = licenseKeyInput.text?.toString()?.trim()
            if (!isFinishing && !isDestroyed && !licenseVerified &&
                rememberKeyCheck.isChecked && current == key
            ) {
                beginLicenseRedemption()
            }
        }, 260L)
    }

    private fun beginLicenseRedemption() {
        if (licenseVerified || redemptionInFlight) return
        redemptionInFlight = true
        loginButton.isEnabled = false
        loginButton.text = "Verifying key…"
        findViewById<TextView>(R.id.hero_caption).text = "Verifying your key…"
        licenseKeyInput.isEnabled = false
        clearKeyError()
        librarySpinner.isEnabled = false
        setInjectionControlsEnabled(false)
        val licenseKey = licenseKeyInput.text?.toString()?.trim()
        if (licenseKey.isNullOrEmpty() || licenseKey.any { it.isISOControl() }) {
            resetLoginState("Invalid key syntax.", focusKey = false)
            return
        }

        hideKeyboard()
        validateLicense(licenseKey)
    }

    private fun forgetRememberedKey() {
        loaderPreferences.setRememberKeyEnabled(false)
        loaderPreferences.clearRememberedKey()
        pendingRememberedKey = null
        if (rememberKeyCheck.isChecked) {
            rememberKeyCheck.isChecked = false
        } else {
        }
    }

    private fun keyLabel(key: String): String {
        val clean = key.trim()
        return if (clean.length >= 12) {
            "•••• ${clean.takeLast(4)}"
        } else {
            "••••"
        }
    }


    private fun setupVisuals() {
        backdrop = findViewById(R.id.phase_backdrop)
        libraryCardSurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.CARD)
        primarySurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.PRIMARY)
        successSurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.SUCCESS)
        settingsSurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.CARD)
        drawerSurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.DRAWER)
        drawerSearchSurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.SEARCH)
        delaySurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.SELECT)
        methodSurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.SELECT)
        modeSurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.SELECT)
        delaySpinner.background = delaySurface
        methodSpinner.background = methodSurface
        findViewById<View>(R.id.radioGroup).background = modeSurface
        fieldSurface = SketchFieldDrawable(resources.displayMetrics.density)
        findViewById<View>(R.id.key_field).background = fieldSurface
        heroIllustration = findViewById(R.id.hero_art)
        headlineView = findViewById(R.id.hero_headline)
        headlineView.onBuyNowClick = {
            playTap()
            openStorefront()
        }
        findViewById<View>(R.id.library_card).background = libraryCardSurface
        loginButton.background = primarySurface
        findViewById<View>(R.id.success_section).background = successSurface
        findViewById<View>(R.id.operation_section).background = settingsSurface
        libraryDrawer.background = drawerSurface
        librarySearch.background = drawerSearchSurface
        loginButton.text = "Redeem key"
        loginButton.isEnabled = true
        updateTheme(0f)
    }

    private fun clearAuthenticatedPhase() {
        setSignedInControlsVisible(false)
        setInjectionControlsEnabled(false)
        licenseVerified = false
        lastRevision = ""
        redemptionInFlight = false
        authenticatedLibrary = null
        redeemedGame = null
        redeemedKey = null
        isPreparingLibrary = false
        selectedLibrary = SelectedLibrary()
        Glide.with(this).clear(appBanner)
        appBanner.setImageResource(R.drawable.shai_mark)
        findViewById<TextView>(R.id.library_name).text = "No library selected"
        findViewById<TextView>(R.id.library_game).text = "Redeem your key to continue"
        findViewById<View>(R.id.library_card).contentDescription = "Choose your library"
        findViewById<TextView>(R.id.library_version).visibility = View.GONE
        findViewById<TextView>(R.id.library_status).apply {
            text = "KEY REQUIRED"
            visibility = View.GONE
            background = null
        }
        lastPillKey = null
        libraryCardSurface.selected = false
        keyFingerprint.text = ""
        keyFingerprint.visibility = View.GONE
        allLibraries.clear()
        filteredLibraries.clear()
        if (::librarySpinner.isInitialized) updateSpinnerWithFilteredData()
        refreshLibraryDrawer()
        isReadyToLaunch = false
        hasLaunchedGame = false
        findViewById<View>(R.id.license_section).visibility = View.VISIBLE
        findViewById<View>(R.id.success_section).visibility = View.GONE
        hideSuccessDetail()
        findViewById<TextView>(R.id.hero_caption).text = "Enter your key to access libraries."
        appBanner.isEnabled = true
        licenseKeyInput.isEnabled = true
        librarySpinner.isEnabled = true
        loginButton.text = "Redeem key"
        loginButton.isEnabled = true
        animateToPhase(0f)
    }


    private val viewCache = HashMap<Int, View>()

    private fun cv(id: Int): View = viewCache.getOrPut(id) { findViewById(id) }

    private fun tv(id: Int): TextView = cv(id) as TextView


    private val phaseColorMatrix = ColorMatrix()

    private fun animateToPhase(target: Float) {
        phaseAnimator?.cancel()
        phaseTarget = target
        if (!ValueAnimator.areAnimatorsEnabled()) {
            updateTheme(target)
            return
        }
        phaseAnimator = ValueAnimator.ofFloat(phaseProgress, target).apply {

            duration = if (target < phaseProgress) ShaiMotion.PHASE_OUT_MS else ShaiMotion.PHASE_IN_MS
            interpolator = ShaiMotion.easeInOut
            addUpdateListener { updateTheme(it.animatedValue as Float) }
            start()
        }
    }

    private fun updateTheme(progress: Float) {
        phaseProgress = progress.coerceIn(0f, 1f)
        backdrop.phase = materialProgress
        libraryCardSurface.phase = materialProgress
        primarySurface.phase = materialProgress
        successSurface.phase = materialProgress
        settingsSurface.phase = materialProgress
        drawerSurface.phase = materialProgress
        drawerSearchSurface.phase = materialProgress
        delaySurface.phase = materialProgress
        methodSurface.phase = materialProgress
        modeSurface.phase = materialProgress
        fieldSurface.phase = materialProgress
        (delaySpinner as ClaySpinner).materialPhase = materialProgress
        (methodSpinner as ClaySpinner).materialPhase = materialProgress
        findViewById<View>(R.id.radioGroup).invalidate()
        heroIllustration.phase = materialProgress
        headlineView.setPhase(phaseProgress >= .55f)
        greetingClock.setEnabled(phaseProgress >= .55f)
        val clay = materialProgress >= .5f
        val ink = ShaiPalette.blend(ShaiPalette.ink, ShaiPalette.clayInk, materialProgress)
        val secondary = ShaiPalette.blend(ShaiPalette.pencil, ShaiPalette.clayMuted, materialProgress)
        val accent = ShaiPalette.blend(ShaiPalette.draft, ShaiPalette.clayInk, materialProgress)
        val displaySignedIn = phaseProgress >= .55f
        val density = resources.displayMetrics.density
        val titleIds = intArrayOf(
            R.id.brand_title, R.id.hero_greeting, R.id.theme_button, R.id.library_name,
            R.id.success_title, R.id.drawer_title, R.id.remember_title,
            R.id.radio_auto, R.id.radio_manual
        )
        val secondaryIds = intArrayOf(
            R.id.library_game,
            R.id.library_version, R.id.hero_caption,
            R.id.license_heading, R.id.footer_text, R.id.library_count,
            R.id.success_detail, R.id.control_hint,
            R.id.operation_note
        )
        titleIds.forEach { tv(it).setTextColor(ink) }
        secondaryIds.forEach { tv(it).setTextColor(secondary) }
        intArrayOf(
            R.id.about_button, R.id.drawer_about,
            R.id.change_key_link, R.id.operation_heading,
            R.id.method_label, R.id.delay_label, R.id.mode_label, R.id.key_fingerprint
        ).forEach { tv(it).setTextColor(accent) }
        tv(R.id.library_status).setTextColor(accent)
        tv(R.id.success_emblem).setTextColor(
            ShaiPalette.blend(ShaiPalette.draft, ShaiPalette.clayInk, materialProgress)
        )
        findViewById<ImageView>(R.id.library_arrow).setColorFilter(secondary)
        loginButton.setTextColor(
            if (loginButton.isEnabled) {
                ShaiPalette.blend(ShaiPalette.ink, ShaiPalette.clayInk, materialProgress)
            } else {
                secondary
            }
        )
        licenseKeyInput.setTextColor(ink)
        licenseKeyInput.setHintTextColor(secondary)
        licenseKeyInputLayout.setHintTextColor(ColorStateList.valueOf(secondary))
        findViewById<EditText>(R.id.library_search).apply {
            setTextColor(ink)
            setHintTextColor(secondary)
        }
        progressBar.progressTintList = ColorStateList.valueOf(
            ShaiPalette.blend(ShaiPalette.ink, ShaiPalette.clayPinkDeep, materialProgress)
        )
        progressBar.progressBackgroundTintList = ColorStateList.valueOf(
            ShaiPalette.blend(ShaiPalette.paperCard, ShaiPalette.claySunken, materialProgress)
        )
        val successSection = cv(R.id.success_section)
        if (successSection.visibility == View.VISIBLE) {
            val reveal = ((phaseProgress - .30f) / .70f).coerceIn(0f, 1f)
            successSection.alpha = reveal
            successSection.translationY = (1f - reveal) * 16f * density
            val scale = .975f + .025f * reveal
            successSection.scaleX = scale
            successSection.scaleY = scale
        }
        phaseColorMatrix.setSaturation(phaseProgress)
        appBanner.colorFilter = ColorMatrixColorFilter(phaseColorMatrix)
        if (lastCourtToggle != clay) {

            val box = if (clay) R.drawable.checkbox_clay else R.drawable.checkbox_sheet
            (rememberKeyCheck as AnimatedRememberBox).invalidate()
            tv(R.id.success_emblem).setBackgroundResource(
                if (clay) R.drawable.seal_clay else R.drawable.seal_ring
            )
            lastCourtToggle = clay
        }
        applyStatusChrome(clay)
        val handMode = !clay
        if (lastHandStyle != handMode) {
            if (::delayAdapter.isInitialized) delayAdapter.applyPhase(materialProgress)
            if (::methodAdapter.isInitialized) methodAdapter.applyPhase(materialProgress)
            lastHandStyle = handMode
        }
        if (lastDisplayedSignedIn != displaySignedIn) {
            headlineView.visibility = if (displaySignedIn) View.GONE else View.VISIBLE
            tv(R.id.hero_greeting).visibility = if (displaySignedIn) View.VISIBLE else View.GONE
            tv(R.id.hero_caption).apply {
                text = "Enter your key to access libraries."
                visibility = if (displaySignedIn) View.GONE else View.VISIBLE
            }

            heroIllustration.rotation = if (displaySignedIn) 0f else -1.5f
            applyTypefaces(clay)
            findViewById<TextView>(R.id.library_status).apply {
                text = when {
                    selectedLibrary.name.isBlank() && !licenseVerified -> "KEY REQUIRED"
                    selectedLibrary.name.isBlank() -> "CHOOSE LIBRARY"
                    isReadyToLaunch -> "READY"
                    isPreparingLibrary -> "PREPARING"
                    else -> "SELECTED"
                }
                visibility = View.GONE
                background = null
            }
            lastPillKey = null
            lastDisplayedSignedIn = displaySignedIn
        }
        findViewById<ImageButton>(R.id.drawer_close).setColorFilter(accent)

        drawerScrim.setBackgroundColor(
            ShaiPalette.blend(Color.argb(185, 0, 0, 0), Color.argb(82, 43, 35, 64), materialProgress)
        )
        val systemBar = ShaiPalette.blend(ShaiPalette.paper, ShaiPalette.clayBg, materialProgress)
        window.statusBarColor = systemBar
        window.navigationBarColor = systemBar

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            if (clay && ShaiPalette.night > .5f) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        for (i in 0 until libraryList.childCount) {
            styleDrawerRow(libraryList.getChildAt(i))
        }
    }

    private fun styleDrawerRow(row: View) {
        val surface = row.background as? PhaseSurfaceDrawable
            ?: PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.ROW).also { row.background = it }
        surface.phase = materialProgress
        val clay = materialProgress >= .5f
        val main = ShaiPalette.blend(ShaiPalette.ink, ShaiPalette.clayInk, materialProgress)
        val sub = ShaiPalette.blend(ShaiPalette.pencil, ShaiPalette.clayMuted, materialProgress)
        intArrayOf(R.id.drawer_name, R.id.drawer_meta, R.id.drawer_package).forEachIndexed { index, id ->
            val cell = row.findViewById<TextView>(id) ?: return@forEachIndexed
            cell.setTextColor(if (index == 0) main else sub)
            cell.typeface = when (index) {
                0 -> if (clay) ShaiType.display(this) else ShaiType.sheetDisplay(this)
                else -> if (clay) ShaiType.body(this) else ShaiType.sheet(this)
            }
        }
        val status = row.findViewById<TextView>(R.id.drawer_status) ?: return
        if (status.getTag(R.id.clay_pill) != clay) {
            status.setTag(R.id.clay_pill, clay)
            applyPill(status, row.isEnabled, clay)
        }
    }


    private fun applyPill(pill: TextView, available: Boolean, clay: Boolean) {
        pill.setBackgroundResource(
            when {
                clay && available -> R.drawable.pill_mint
                clay -> R.drawable.pill_pink
                available -> R.drawable.status_pill
                else -> R.drawable.maintenance_pill
            }
        )
        pill.setTextColor(
            when {
                clay -> ShaiPalette.clayInk
                available -> ContextCompat.getColor(this, R.color.loader_status_active)
                else -> ContextCompat.getColor(this, R.color.loader_status_maintenance)
            }
        )
        pill.typeface = if (clay) ShaiType.label(this) else ShaiType.sheetDisplay(this)
    }


    private fun applyStatusChrome(clay: Boolean) {
        val pill = tv(R.id.library_status)
        val label = pill.text?.toString().orEmpty()
        val meaningful = label == "READY" || label == "PREPARING" || label == "OFFLINE"
        val visible = clay && meaningful
        val key = "$clay/$label"
        if (lastPillKey == key) return
        lastPillKey = key
        val dp = resources.displayMetrics.density
        pill.visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) {
            pill.background = null
            pill.setPadding(0, 0, 0, 0)
            return
        }
        pill.setBackgroundResource(
            when (label) {
                "READY" -> R.drawable.pill_mint
                "OFFLINE" -> R.drawable.pill_pink
                else -> R.drawable.pill_peri
            }
        )
        val padH = (9 * dp).toInt()
        val padV = (4 * dp).toInt()
        pill.setPadding(padH, padV, padH, padV)
        pill.setTextColor(ShaiPalette.clayInk)
        pill.typeface = ShaiType.label(this)
    }


    private fun applyTypefaces(clay: Boolean) {
        val display = if (clay) ShaiType.display(this) else ShaiType.sheetDisplay(this)
        val label = if (clay) ShaiType.label(this) else ShaiType.sheetDisplay(this)
        val body = if (clay) ShaiType.body(this) else ShaiType.sheet(this)
        intArrayOf(
            R.id.brand_title, R.id.hero_greeting, R.id.library_name, R.id.drawer_title,
            R.id.operation_heading
        ).forEach { tv(it).typeface = display }
        intArrayOf(
            R.id.remember_title, R.id.license_heading, R.id.radio_auto,
            R.id.radio_manual, R.id.library_status, R.id.success_title,
            R.id.method_label, R.id.delay_label, R.id.mode_label
        ).forEach { tv(it).typeface = label }
        intArrayOf(
            R.id.hero_caption, R.id.library_game, R.id.library_version,
            R.id.footer_text, R.id.library_count,
            R.id.success_detail, R.id.control_hint,
            R.id.operation_note, R.id.change_key_link,
            R.id.about_button, R.id.drawer_about
        ).forEach { tv(it).typeface = body }
        loginButton.typeface = label

        tv(R.id.brand_title).letterSpacing = if (clay) -0.01f else -0.015f
        tv(R.id.operation_heading).letterSpacing = if (clay) -0.005f else 0f
        tv(R.id.drawer_about).letterSpacing = if (clay) 0f else 0.08f
    }

    private fun updateModeSegments() {
        radioAuto.text = "AUTO"
        radioManual.text = "MANUAL"
        listOf(radioAuto, radioManual).forEach {
            it.background = null
            it.typeface = if (it.isChecked) ShaiType.label(this) else ShaiType.body(this)
        }
        (radioGroup as LiquidModeGroup).select(radioGroup.checkedRadioButtonId, radioGroup.isLaidOut)
    }

    private fun showThemePicker() {
        val values = listOf("pastel", "midnight", "notebook")
        themeDialog = ClayChoiceDialog(this, "Appearance", listOf("Default Pastel Clay", "Midnight Clay", "Conceptual Sketch"),
            values.indexOf(loaderPreferences.getTheme()), materialProgress) { index ->
            loaderPreferences.saveTheme(values[index])
            animateTheme()
            playTap()
        }.apply { show() }
    }

    private fun animateTheme() {
        themeAnimator?.cancel()
        val night = if (loaderPreferences.getTheme() == "midnight") 1f else 0f
        val notebook = if (loaderPreferences.getTheme() == "notebook") 1f else 0f
        val oldNight = ShaiPalette.night; val oldNotebook = notebookFraction
        fun apply(t: Float) {
            ShaiPalette.night = oldNight + (night-oldNight)*t
            notebookFraction = oldNotebook + (notebook-oldNotebook)*t
            lastHandStyle = null; lastDisplayedSignedIn = null
            updateTheme(phaseProgress)
            delayAdapter.applyPhase(materialProgress); methodAdapter.applyPhase(materialProgress)
        }
        if (!ValueAnimator.areAnimatorsEnabled()) { apply(1f); return }
        themeAnimator = ValueAnimator.ofFloat(0f,1f).apply {
            duration=InteractionMotion.CHANGE_MS;interpolator=ShaiMotion.easeOut
            addUpdateListener { apply(it.animatedValue as Float) };start()
        }
    }

    private fun clearKeyError() {
        licenseKeyInputLayout.error = null
        findViewById<TextView>(R.id.key_error).apply { text="";visibility=View.INVISIBLE }
        if (::errorMotion.isInitialized) errorMotion.to(0f)
    }
    private fun showKeyError(message: String) {
        findViewById<TextView>(R.id.key_error).apply {
            text=message;visibility=View.VISIBLE;InteractionMotion.reveal(this)
        }
        errorMotion.to(1f)
    }

    private fun loadArtwork(view: RoundedArtworkView, url: String) {
        view.loading = url.isNotBlank()
        Glide.with(this).load(url.ifBlank { null }).error(R.drawable.shai_mark)
            .placeholder(R.drawable.shai_mark).centerCrop()
            .listener(object : com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable> {
                override fun onLoadFailed(e: com.bumptech.glide.load.engine.GlideException?, model: Any?, target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>, first: Boolean): Boolean {
                    view.loading=false;return false
                }
                override fun onResourceReady(resource: android.graphics.drawable.Drawable, model: Any, target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>?, source: com.bumptech.glide.load.DataSource, first: Boolean): Boolean {
                    view.loading=false
                    if (first) InteractionMotion.reveal(view)
                    return false
                }
            }).into(view)
    }

    private fun setupDelaySpinner() {
        val delayOptions = arrayOf("None", "1 second", "2 seconds", "3 seconds", "4 seconds", "5 seconds")
        delayAdapter = SimpleSpinnerAdapter(this, delayOptions)
        delaySpinner.adapter = delayAdapter
        delayAdapter.applyPhase(phaseProgress)
    }

    private fun setupMethodSpinner() {
        val methodOptions = arrayOf("Method 1", "Method 2", "Method 3")
        methodAdapter = SimpleSpinnerAdapter(this, methodOptions)
        methodSpinner.adapter = methodAdapter
        methodAdapter.applyPhase(phaseProgress)
    }

    private fun saveLicenseKeyForLibrary(libraryName: String, licenseKey: String) {
        loaderPreferences.licenses.saveForLibrary(libraryName, licenseKey)
    }

    private fun getLicenseKeyForLibrary(libraryName: String): String? {
        return loaderPreferences.licenses.getForLibrary(libraryName)
    }

    private fun loadLibraryCatalog() {
        lifecycleScope.launch {
            val root = catalogClient.load().getOrElse { error ->
                Toast.makeText(this@MainActivity, error.message ?: "Failed to load panel catalog", Toast.LENGTH_SHORT).show()
                if (!licenseVerified && !redemptionInFlight) { loginButton.isEnabled = true; maybeAutoLogin() }
                return@launch
            }
            lastRevision = root.optString("REVISION")

            val meta = root.optJSONObject("META")
            if (meta != null) {
                val requiredCode = meta.optInt("APP_VERSION_CODE", -1)
                val reason = meta.optString("VERSION_REASON", "Update required.")
                val updateUrl = meta.optString("UPDATE_URL")

                val currentCode = getAppVersionCode()
                if (requiredCode != -1 && currentCode < requiredCode) {
                    showVersionMismatchDialog(reason, updateUrl)
                    return@launch
                }
            }


            refreshLibraryDrawer()
            if (!licenseVerified && !redemptionInFlight) {
                loginButton.text = "Redeem key"
                loginButton.isEnabled = true
                maybeAutoLogin()
            }
        }
    }

    private fun openStore() {
        val storeIntent = Intent(Intent.ACTION_VIEW, Uri.parse(STORE_URL))
        try {
            startActivity(storeIntent)
        } catch (error: Exception) {
            Log.w("SHAI_LOADER", "Unable to open the store link", error)
            showToast("Unable to open store")
        }
    }


    private fun openStorefront() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SHOP_URL)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        try {
            startActivity(intent)
        } catch (error: Exception) {
            Log.w("SHAI_LOADER", "Unable to open the SHAI storefront", error)
            showToast("Unable to open the store")
        }
    }


    private fun refreshLibraryCardStatus() {
        if (!::libraryCardSurface.isInitialized) return
        val label = when {
            !licenseVerified -> "KEY REQUIRED"
            selectedLibrary.name.isBlank() -> "CHOOSE LIBRARY"
            isReadyToLaunch -> "READY"
            isPreparingLibrary -> "PREPARING"
            else -> "SELECTED"
        }
        tv(R.id.library_status).text = label
        lastPillKey = null
        applyStatusChrome(phaseProgress >= .5f)
    }

    private fun setupLibraryDrawer() {
        libraryDrawer.layoutParams = libraryDrawer.layoutParams.apply {
            width = minOf((340 * resources.displayMetrics.density).toInt(), resources.displayMetrics.widthPixels - (20 * resources.displayMetrics.density).toInt())
        }
        libraryDrawer.visibility = View.GONE
        libraryDrawer.post { if (!isDrawerOpen) libraryDrawer.translationX = drawerClosedX() }

        findViewById<View>(R.id.drawer_close).setOnClickListener {
            playTap()
            setLibraryDrawerOpen(false)
        }
        drawerScrim.setOnClickListener {
            playTap()
            setLibraryDrawerOpen(false)
        }

        librarySearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard()
                true
            } else {
                false
            }
        }

        librarySearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                refreshLibraryDrawer(text?.toString().orEmpty())
            }
            override fun afterTextChanged(editable: Editable?) = Unit
        })

        findViewById<View>(R.id.drawer_about).setOnClickListener {
            playTap()
            setLibraryDrawerOpen(false)
            openStore()
        }

        libraryCount.contentDescription = "Tap to refresh panel libraries"
        libraryCount.setOnClickListener { refreshEthnirCatalog(true) }
        refreshLibraryDrawer()
    }

    private fun refreshEthnirCatalog(force: Boolean = false) {
        if (!licenseVerified || redemptionInFlight || isPreparingLibrary || refreshInFlight) return
        refreshInFlight = true
        val currentKey = redeemedKey
        lifecycleScope.launch {
            try {
                val rev = catalogClient.revision().getOrThrow()
                if (!force && rev == lastRevision) return@launch
                val root = catalogClient.load().getOrThrow()
                if (!licenseVerified || redeemedKey != currentKey || isPreparingLibrary) return@launch
                val items = root.getJSONArray("DATA")
                val previous = selectedLibrary
                allLibraries.clear()
                for (i in 0 until items.length()) allLibraries.add(items.getJSONObject(i))
                lastRevision = root.getString("REVISION")
                filterLibraries(false)
                val current = allLibraries.firstOrNull { it.optString("EDITION") == previous.edition }
                if (previous.edition.isNotBlank() && current != null && LibraryMetadata.isActive(current)) {
                    handleSelectedJsonData(current)
                    if (previous.releaseId != selectedLibrary.releaseId) hideSuccessDetail()
                } else {
                    selectedLibrary = SelectedLibrary()
                    isReadyToLaunch = false
                    hasLaunchedGame = false
                    libraryCardSurface.selected = false
                    tv(R.id.library_name).text = "Choose your library"
                    tv(R.id.library_game).text = EthnirPanel.GAME
                    tv(R.id.library_version).visibility = View.GONE
                    loginButton.text = if (filteredLibraries.isEmpty()) "No libraries available" else "Choose library"
                    loginButton.isEnabled = filteredLibraries.isNotEmpty()
                    hideSuccessDetail()
                    refreshLibraryCardStatus()
                }
                refreshLibraryDrawer()
                if (force) showToast("Panel catalog refreshed")
            } catch (error: Exception) {
                if (force) showToast(error.message ?: "Panel refresh failed")
            } finally { refreshInFlight = false }
        }
    }

    private fun drawerClosedX(): Float {
        val params = libraryDrawer.layoutParams as? ViewGroup.MarginLayoutParams
        val width = libraryDrawer.width.takeIf { it > 0 } ?: params?.width ?: 0
        val margin = params?.marginStart ?: 0
        val offset = (width + margin).toFloat()
        return if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) offset else -offset
    }


    private fun parkLibraryDrawer() {
        if (!::libraryDrawer.isInitialized) return
        libraryDrawer.animate().cancel()
        drawerScrim.animate().cancel()
        libraryDrawer.translationX = drawerClosedX()
        libraryDrawer.visibility = View.GONE
        drawerScrim.alpha = 0f
        drawerScrim.visibility = View.GONE
        setMainContentBlur(false)
    }

    private fun setLibraryDrawerOpen(open: Boolean) {
        if (isDrawerOpen == open) return
        isDrawerOpen = open
        libraryDrawer.animate().cancel()
        drawerScrim.animate().cancel()
        if (!ValueAnimator.areAnimatorsEnabled()) {
            libraryDrawer.visibility = if (open) View.VISIBLE else View.GONE
            drawerScrim.visibility = if (open) View.VISIBLE else View.GONE
            drawerScrim.alpha = if (open) 1f else 0f
            libraryDrawer.translationX = if (open) 0f else drawerClosedX()
            setMainContentBlur(open)
            return
        }

        if (open) {
            if (drawerScrim.visibility != View.VISIBLE) drawerScrim.alpha = 0f
            drawerScrim.visibility = View.VISIBLE
            drawerScrim.animate()
                .alpha(1f)
                .setDuration(ShaiMotion.SCRIM_OPEN_MS)
                .setInterpolator(ShaiMotion.easeOut)
                .start()


            if (libraryDrawer.visibility != View.VISIBLE) {
                libraryDrawer.translationX = drawerClosedX()
            }
            libraryDrawer.visibility = View.VISIBLE
            libraryDrawer.animate()
                .translationX(0f)
                .setDuration(ShaiMotion.DRAWER_OPEN_MS)
                .setInterpolator(ShaiMotion.easeDrawer)
                .start()
            setMainContentBlur(true)
            animateDrawerRows()
        } else if (libraryDrawer.width > 0) {
            libraryDrawer.animate()
                .translationX(drawerClosedX())
                .setDuration(ShaiMotion.DRAWER_CLOSE_MS)
                .setInterpolator(ShaiMotion.easeDrawer)
                .withEndAction { if (!isDrawerOpen) libraryDrawer.visibility = View.GONE }
                .start()

            drawerScrim.animate()
                .alpha(0f)
                .setDuration(ShaiMotion.SCRIM_CLOSE_MS)
                .setInterpolator(ShaiMotion.easeOut)
                .withEndAction { if (!isDrawerOpen) drawerScrim.visibility = View.GONE }
                .start()
            setMainContentBlur(false)
        } else {
            libraryDrawer.visibility = View.GONE
            drawerScrim.animate()
                .alpha(0f)
                .setDuration(ShaiMotion.SCRIM_CLOSE_MS)
                .setInterpolator(ShaiMotion.easeOut)
                .withEndAction { if (!isDrawerOpen) drawerScrim.visibility = View.GONE }
                .start()
            setMainContentBlur(false)
        }
    }


    private fun animateDrawerRows() {
        if (!::libraryList.isInitialized) return
        val density = resources.displayMetrics.density


        for (index in 0 until minOf(libraryList.childCount, 12)) {
            val row = libraryList.getChildAt(index)
            row.animate().cancel()
            if (!ValueAnimator.areAnimatorsEnabled()) {
                row.alpha = if (row.isEnabled) 1f else .6f
                row.translationX = 0f
                continue
            }
            val restingAlpha = if (row.isEnabled) 1f else .6f
            InteractionMotion.rest(row, restingAlpha)
            row.alpha = 0f
            row.translationX = 14f * density
            row.animate()
                .alpha(restingAlpha)
                .translationX(0f)
                .setStartDelay(90L + minOf(index, 7) * ShaiMotion.ROW_STAGGER_MS)
                .setDuration(ShaiMotion.ROW_MS)
                .setInterpolator(ShaiMotion.easeOut)
                .start()
        }
    }

    @Suppress("NewApi")
    private fun setMainContentBlur(enabled: Boolean) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return
        mainScroll.setRenderEffect(
            if (enabled) {
                RenderEffect.createBlurEffect(6f, 6f, Shader.TileMode.CLAMP)
            } else {
                null
            }
        )
    }

    private fun refreshLibraryDrawer(query: String = librarySearch.text?.toString().orEmpty()) {
        if (!::libraryList.isInitialized) return

        val normalizedQuery = query.trim()
        val visibleLibraries = allLibraries.filter { library ->
            normalizedQuery.isBlank() ||
                library.optString("NAME").contains(normalizedQuery, ignoreCase = true) ||
                library.optString("GAME").contains(normalizedQuery, ignoreCase = true) ||
                library.optString("TYPE").contains(normalizedQuery, ignoreCase = true)
        }

        libraryList.removeAllViews()
        if (catalogLoading) {
            libraryCount.text = "Loading libraries…"
            repeat(2) {
                libraryList.addView(SkeletonView(this), LinearLayout.LayoutParams(-1, (84 * resources.displayMetrics.density).toInt()))
            }
            return
        }
        libraryCount.text = when {
            !licenseVerified -> "Redeem a key first"
            allLibraries.isEmpty() -> "No libraries published"
            else -> resources.getQuantityString(R.plurals.library_count, visibleLibraries.size, visibleLibraries.size)
        }

        if (visibleLibraries.isEmpty()) {
            val emptyState = TextView(this).apply {
                text = when {
                    !licenseVerified -> "Redeem a key to view your libraries."
                    allLibraries.isEmpty() -> "No libraries are available for this key."
                    else -> "No results. Try another search."
                }

                setTextColor(ShaiPalette.clayMuted)
                typeface = ShaiType.body(this@MainActivity)
                textSize = 15f
                setPadding(16, 24, 16, 24)
            }
            libraryList.addView(emptyState)
            return
        }

        visibleLibraries.forEach { library ->
            val row = layoutInflater.inflate(R.layout.item_library_drawer, libraryList, false)
            val name = library.optString("NAME").trim().ifBlank { "Unnamed library" }
            val packageName = library.optString("GAME").trim()
            val version = LibraryMetadata.versionLabel(library)
            val gameLabel = LibraryMetadata.gameLabel(library)
            val meta = listOf(gameLabel, version).filter { it.isNotBlank() }.joinToString("\n")
            val status = LibraryMetadata.status(library)
            val available = status == "ACTIVE"

            styleDrawerRow(row)
            row.findViewById<TextView>(R.id.drawer_name).text = name
            row.findViewById<TextView>(R.id.drawer_meta).text = meta
            row.findViewById<TextView>(R.id.drawer_package).apply {
                text = packageName
                visibility = if (packageName.isBlank()) View.GONE else View.VISIBLE
            }
            row.findViewById<TextView>(R.id.drawer_status).apply {
                text = status
                applyPill(this, available, phaseProgress >= .5f)
            }

            val selected = available && library.optString("EDITION") == selectedLibrary.edition
            val rowSurface = PhaseSurfaceDrawable(this, PhaseSurfaceDrawable.Kind.ROW)
            rowSurface.phase = phaseProgress
            rowSurface.selected = selected
            row.background = rowSurface
            row.isSelected = selected
            row.isEnabled = available
            row.contentDescription = listOf(name, gameLabel, version, status).filter { it.isNotBlank() }.joinToString(", ")
            row.alpha = if (available) 1f else 0.6f
            InteractionMotion.rest(row, row.alpha)

            loadArtwork(row.findViewById(R.id.drawer_logo), library.optString("LOGO"))

            row.setOnClickListener {
                if (available) {
                    playTap()
                    selectLibraryFromDrawer(library)
                } else {
                    showToast("$name is under maintenance")
                }
            }
            libraryList.addView(row)
        }
    }

    private fun selectLibraryFromDrawer(library: JSONObject) {
        if (isPreparingLibrary) {
            showToast("Finish preparing the current library first")
            return
        }
        if (!LibraryMetadata.isActive(library)) {
            showToast("${library.optString("NAME", "Library")} is under maintenance")
            return
        }
        handleSelectedJsonData(library)
        if (!licenseVerified) licenseKeyInput.setText(getLicenseKeyForLibrary(selectedLibrary.name).orEmpty())
        saveSelectedLibrary(selectedLibrary.name)
        setLibraryDrawerOpen(false)
        if (ValueAnimator.areAnimatorsEnabled()) {
            findViewById<View>(R.id.library_card).apply {
                animate().cancel()
                scaleX = 0.985f
                scaleY = 0.985f
                animate().scaleX(1f).scaleY(1f)
                    .setDuration(ShaiMotion.CARD_CONFIRM_MS)
                    .setInterpolator(ShaiMotion.easeOut)
                    .start()
            }
        }
    }

    private fun filterLibraries(includeTestLibraries: Boolean) {
        showTestLibraries = includeTestLibraries
        filteredLibraries.clear()
        if (includeTestLibraries) {
            filteredLibraries.addAll(allLibraries.filter { library ->
                library.optString("NAME").contains("TEST", ignoreCase = true) &&
                    LibraryMetadata.isActive(library)
            })
        } else {
            filteredLibraries.addAll(allLibraries.filter { library ->
                !library.optString("NAME").contains("TEST", ignoreCase = true) &&
                    LibraryMetadata.isActive(library)
            })
        }
        updateSpinnerWithFilteredData()
    }

    private fun updateSpinnerWithFilteredData() {


        librarySpinner.onItemSelectedListener = null
        val labels = filteredLibraries.map { it.optString("NAME") }
        librarySpinner.adapter = ArrayAdapter<String>(
            this, android.R.layout.simple_spinner_item, labels
        ).apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
    }

    fun handleSelectedJsonData(jsonObject: JSONObject) {
        val nextLibrary = SelectedLibrary.fromJson(jsonObject)
        if (licenseVerified && nextLibrary.type != redeemedGame) {
            showToast("This library is not assigned to your redeemed game")
            return
        }
        val switchedWithinGame = licenseVerified && (selectedLibrary.edition != nextLibrary.edition || selectedLibrary.releaseId != nextLibrary.releaseId)
        selectedLibrary = nextLibrary
        val maintenance = !LibraryMetadata.isActive(jsonObject)
        findViewById<TextView>(R.id.library_name).text = selectedLibrary.name
        findViewById<View>(R.id.library_card).contentDescription =
            "Change library. ${selectedLibrary.name}"
        findViewById<TextView>(R.id.library_game).text = LibraryMetadata.gameLabel(jsonObject)
        findViewById<TextView>(R.id.library_version).apply {
            text = LibraryMetadata.versionLabel(jsonObject)
            visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        libraryCardSurface.selected = selectedLibrary.name.isNotBlank()
        findViewById<TextView>(R.id.library_status).apply {
            text = when {
                maintenance -> "OFFLINE"
                isReadyToLaunch -> "READY"
                licenseVerified -> "SELECTED"
                else -> "AVAILABLE"
            }
            setTextColor(
                ContextCompat.getColor(
                    this@MainActivity,
                    if (maintenance) R.color.loader_status_maintenance else R.color.loader_status_active
                )
            )
            background = null
        }
        if (maintenance) {
            isPreparingLibrary = false
            isReadyToLaunch = false
            loginButton.text = "Unavailable"
            loginButton.isEnabled = false
        } else {
            loginButton.isEnabled = true
            if (licenseVerified) {
                loginButton.text = if (isReadyToLaunch) {
                    if (hasLaunchedGame) "Launch again" else "Launch game"
                } else "Prepare library"
            } else if (!isReadyToLaunch) {
                loginButton.text = "Redeem key"
            }
        }
        val logoUrl = jsonObject.optString("LOGO")
        loadArtwork(appBanner as RoundedArtworkView, logoUrl)

        refreshLibraryDrawer()
        updateTheme(phaseProgress)
        if (switchedWithinGame) {

            isPreparingLibrary = false
            isReadyToLaunch = false
            hasLaunchedGame = false
            remoteLibrarySize = 0
            File(cacheDir, LIBRARY_FILE_NAME).delete()
            hideSuccessDetail()
            loginButton.text = "Prepare library"
            loginButton.isEnabled = true
        } else if (licenseVerified) {
            hideSuccessDetail()
            if (!isReadyToLaunch) {
                loginButton.text = "Prepare library"
                loginButton.isEnabled = true
            }
        }
        applyStatusChrome(phaseProgress >= .5f)
    }

    private fun verifySelectedLibraryAndDownload() {
        val key = redeemedKey ?: return
        val game = redeemedGame ?: return
        val targetName = selectedLibrary.name
        val targetEdition = selectedLibrary.edition
        val targetRelease = selectedLibrary.releaseId
        isPreparingLibrary = true
        refreshLibraryCardStatus()
        loginButton.text = "Verifying…"
        loginButton.isEnabled = false
        librarySpinner.isEnabled = false
        lifecycleScope.launch(Dispatchers.IO) {
            val result = licenseValidator.validate(key, PANEL_URL, game)
            withContext(Dispatchers.Main) {
                if (targetEdition != selectedLibrary.edition || targetRelease != selectedLibrary.releaseId || !licenseVerified) return@withContext
                if (!licenseValidator.isSuccess(result)) {
                    resetLoginState(result)
                } else {
                    authenticatedLibrary = targetName
                    setSuccessDetail("Preparing $targetName…")
                    proceedWithDownload()
                }
            }
        }
    }

    private fun showVersionMismatchDialog(message: String, updateUrl: String?) {
        runOnUiThread {
            val builder = AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("Update required")
                .setMessage(message)
                .setCancelable(false)
                .setNegativeButton("Exit") { _, _ ->
                    finishAffinity()
                }

            if (!updateUrl.isNullOrEmpty()) {
                builder.setPositiveButton("Update") { _, _ ->
                        try {
                        startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse(updateUrl)
                            )
                        )
                        finishAffinity()
                    } catch (e: Exception) {
                        finishAffinity()
                    }
                }
            }

            builder.show()
        }
    }

    private fun getAppVersionCode(): Int {
        return try {
            packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()
        } catch (e: Exception) {
            0
        }
    }

    private fun validateLicense(licenseKey: String) {
        lifecycleScope.launch(Dispatchers.IO) {


            withContext(Dispatchers.Main) { catalogLoading = true; refreshLibraryDrawer() }
            val result = catalogClient.redeem(licenseKey, licenseValidator.deviceSerial())
            val redemption = result.getOrElse { error ->
                withContext(Dispatchers.Main) {
                    catalogLoading = false
                    resetLoginState(error.message ?: "Unable to redeem this key")
                }
                return@launch
            }
            val game = redemption.optString("game")
            val catalog = redemption.optJSONObject("catalog")
            val items = catalog?.optJSONArray("DATA")
            withContext(Dispatchers.Main) {
                catalogLoading = false
                if (items == null) {
                    resetLoginState("Invalid library catalog response")
                    return@withContext
                }
                lastRevision = catalog?.optString("REVISION").orEmpty()
                allLibraries.clear()
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    if (item.optString("TYPE") == game) allLibraries.add(item)
                }
                redemptionInFlight = false
                redeemedGame = game
                redeemedKey = licenseKey
                licenseVerified = true


                filterLibraries(false)
                findViewById<View>(R.id.license_section).visibility = View.GONE
                findViewById<View>(R.id.success_section).apply {
                    visibility = View.VISIBLE


                    if (!ValueAnimator.areAnimatorsEnabled()) alpha = 1f
                }
                sounds.play(ShaiSounds.Cue.SUCCESS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    loginButton.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                }
                findViewById<TextView>(R.id.hero_caption).text =
                    "Choose one library. Nothing downloads until you confirm."
                findViewById<TextView>(R.id.success_title).text = "License key"
                if (rememberKeyCheck.isChecked) {
                    loaderPreferences.saveRememberedKey(licenseKey)
                    pendingRememberedKey = null
                }
                keyFingerprint.apply {
                    text = keyLabel(licenseKey)
                    visibility = View.VISIBLE
                }
                animateToPhase(1f)

                setSignedInControlsVisible(true)
                setInjectionControlsEnabled(false)
                if (filteredLibraries.isEmpty()) {
                    setSuccessDetail(
                        "No active libraries are currently published for ${redemption.optString("game_label", game)}."
                    )
                    loginButton.text = "No libraries available"
                    loginButton.isEnabled = false
                    refreshLibraryDrawer()
                    showToast("No available libraries for this key")
                } else {
                    selectedLibrary = SelectedLibrary()
                    libraryCardSurface.selected = false
                    findViewById<TextView>(R.id.library_name).text = "Choose your library"
                    findViewById<View>(R.id.library_card).contentDescription = "Choose your library"
                    findViewById<TextView>(R.id.library_game).text = redemption.optString("game_label", game)
                    findViewById<TextView>(R.id.library_version).visibility = View.GONE
                    findViewById<TextView>(R.id.library_status).apply {
                        text = "CHOOSE LIBRARY"
                        visibility = View.GONE
                    }
                    hideSuccessDetail()
                    loginButton.text = "Choose library"
                    loginButton.isEnabled = true
                    appBanner.isEnabled = true
                    refreshLibraryDrawer()


                }
            }
        }
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }


    private fun setSuccessDetail(message: String) {
        findViewById<TextView>(R.id.success_detail).apply {
            text = message
            visibility = View.VISIBLE
        }
    }

    private fun hideSuccessDetail() {
        findViewById<TextView>(R.id.success_detail).apply {
            text = ""
            visibility = View.GONE
        }
    }

    private fun saveSelectedLibrary(libraryName: String) {
        loaderPreferences.licenses.saveSelectedLibrary(libraryName)
    }

    private fun resetLoginState(message: String, focusKey: Boolean = true) {
        val savedKeyRejected = autoLoginStarted && pendingRememberedKey != null
        pendingRememberedKey = null

        sounds.play(ShaiSounds.Cue.ERROR)
        isPreparingLibrary = false
        clearAuthenticatedPhase()
        showKeyError(LicenseErrors.presentation(message))
        val serverProblem = listOf("catalog", "panel", "server", "response", "connection", "HTTP", "maintenance")
            .any { message.contains(it, ignoreCase = true) }
        findViewById<TextView>(R.id.hero_caption).text = when {
            serverProblem -> "The license service is unavailable. Try again later."
            savedKeyRejected -> "The saved key was not accepted. Check it, or turn off Remember."
            else -> "Check the key and try again."
        }
        loginButton.text = "Redeem key"
        loginButton.isEnabled = true
        licenseKeyInput.isEnabled = true
        librarySpinner.isEnabled = true
        setInjectionControlsEnabled(true)
        isReadyToLaunch = false
        if (focusKey) {
            revealKeyEntry()
        }
    }


    private fun revealKeyEntry() {
        val target = findViewById<View>(R.id.license_section)
        mainScroll.post {
            if (licenseVerified) return@post
            licenseKeyInput.requestFocus()
            mainScroll.smoothScrollTo(0, target.top)
        }
    }

    private fun hideKeyboard() {
        val manager = getSystemService(InputMethodManager::class.java) ?: return
        manager.hideSoftInputFromWindow(licenseKeyInput.windowToken, 0)
    }


    private fun setSignedInControlsVisible(visible: Boolean) {
        val views = listOf(
            findViewById<View>(R.id.library_card),
            findViewById<View>(R.id.operation_section)
        )
        if (visible) {
            val density = resources.displayMetrics.density
            views.forEachIndexed { index, view ->
                view.animate().cancel()
                view.visibility = View.VISIBLE
                if (!ValueAnimator.areAnimatorsEnabled()) {
                    view.alpha = 1f
                    view.translationY = 0f
                    return@forEachIndexed
                }
                InteractionMotion.rest(view, 1f)
                view.alpha = 0f
                view.translationY = 12f * density
                view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(120L + index * ShaiMotion.ROW_STAGGER_MS)
                    .setDuration(ShaiMotion.ROW_MS)
                    .setInterpolator(ShaiMotion.easeOut)
                    .start()
            }
        } else {
            views.forEach { view ->
                view.animate().cancel()
                view.alpha = 1f
                view.translationY = 0f
                view.visibility = View.GONE
            }
        }
    }


    private fun setInjectionControlsEnabled(enabled: Boolean) {
        listOf(delaySpinner, methodSpinner, radioGroup, radioAuto, radioManual).forEach { view ->
            view.isEnabled = enabled
            view.alpha = if (enabled) 1f else .45f
        }
    }

    private fun proceedWithDownload() {
        val selected = selectedLibrary
        if (selected.type != redeemedGame || selected.edition.isBlank() || selected.releaseId.isBlank()) {
            resetLoginState("No published release selected", focusKey = false)
            return
        }
        isPreparingLibrary = true
        loginButton.isEnabled = false
        librarySpinner.isEnabled = false
        progressBar.visibility = View.VISIBLE
        progressBar.progress = 0
        refreshLibraryCardStatus()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val directory = File(filesDir, "verified-releases")
                    if (!directory.isDirectory && !directory.mkdirs()) throw java.io.IOException("Cannot create release directory")
                    val destination = File(directory, selected.edition + ".so")
                    EthnirPanel.download(selected.edition, selected.releaseId, destination) { percent ->
                        runOnUiThread { if (!isDestroyed && isPreparingLibrary) progressBar.progress = percent }
                    }
                }
            }
            if (!licenseVerified || selectedLibrary.edition != selected.edition ||
                selectedLibrary.releaseId != selected.releaseId) return@launch
            progressBar.visibility = View.GONE
            isPreparingLibrary = false
            librarySpinner.isEnabled = true
            loginButton.isEnabled = true
            result.fold(onSuccess = {
                isReadyToLaunch = true
                hasLaunchedGame = false
                loginButton.text = "Launch game"
                setSuccessDetail(selected.name + " verified. Tap Launch game to open CODM Garena.")
                showToast("Release verified")
                sounds.play(ShaiSounds.Cue.READY)
            }, onFailure = {
                isReadyToLaunch = false
                hasLaunchedGame = false
                loginButton.text = "Retry download"
                setSuccessDetail(it.message ?: "Unable to verify release")
                showToast("Release download failed")
            })
            refreshLibraryCardStatus()
        }
    }

    private fun launchVerifiedGame() {
        if (!licenseVerified || isPreparingLibrary || !isReadyToLaunch) return
        val selected = selectedLibrary
        val key = redeemedKey ?: return
        val game = redeemedGame ?: return
        if (selected.edition.isBlank() || selected.releaseId.isBlank() || selected.gamePackage.isBlank()) {
            setSuccessDetail("No game launch target is configured for this release.")
            return
        }
        isPreparingLibrary = true
        loginButton.isEnabled = false
        loginButton.text = "Checking release…"
        lifecycleScope.launch {
            val check = withContext(Dispatchers.IO) {
                runCatching {
                    val validation = licenseValidator.validate(key, PANEL_URL, game)
                    if (!licenseValidator.isSuccess(validation))
                        throw java.io.IOException(validation)
                    val cachedFile = File(File(filesDir, "verified-releases"), selected.edition + ".so")
                    EthnirPanel.verifyCachedRelease(selected.edition, selected.releaseId, cachedFile)
                }
            }
            if (!licenseVerified || selectedLibrary.edition != selected.edition ||
                selectedLibrary.releaseId != selected.releaseId || redeemedKey != key) return@launch
            isPreparingLibrary = false
            loginButton.isEnabled = true
            check.fold(
                onSuccess = {
                    if (launchGame(selected.gamePackage)) {
                        hasLaunchedGame = true
                        loginButton.text = "Launch again"
                        setSuccessDetail("CODM Garena launch requested. The verified library was not injected.")
                    } else {
                        loginButton.text = if (hasLaunchedGame) "Launch again" else "Launch game"
                        setSuccessDetail("Unable to open CODM Garena. Check that the game is installed.")
                    }
                },
                onFailure = { error ->
                    loginButton.text = if (hasLaunchedGame) "Launch again" else "Launch game"
                    setSuccessDetail(error.message ?: "Release verification failed. Try again.")
                }
            )
            refreshLibraryCardStatus()
        }
    }

    private fun isLibraryReady(): Boolean {
        val libraryFile = File(cacheDir, LIBRARY_FILE_NAME)
        return libraryFile.isFile && libraryFile.length() > 0L
    }

    private fun injectLibrary(libraryFileName: String) {
        val current = selectedLibrary
        if (current.jniKey.isBlank()) {
            setSuccessDetail("The ETHNIR release has no verified native loader KEY. Injection is unavailable.")
            loginButton.isEnabled = true
            return
        }
        val libraryFile = File(cacheDir, libraryFileName)
        if (!libraryFile.isFile || libraryFile.length() == 0L) {
            setSuccessDetail("Native library is missing. Download the release again.")
            loginButton.isEnabled = true
            return
        }
        loginButton.isEnabled = false
        lifecycleScope.launch(Dispatchers.IO) {
            val command = runCatching {
                assetExtractor.extractAll()
                InjectionCommandBuilder.build(
                    cacheDirectory = cacheDir,
                    library = current,
                    libraryFileName = libraryFileName,
                    injectionMethod = injectionMethod,
                    hasRootAccess = commandRunner.hasRootAccess()
                )
            }
            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed || selectedLibrary != current) return@withContext
                command.fold(
                    onSuccess = { cmd ->
                        commandRunner.run(cmd) { result ->
                            if (!isFinishing && !isDestroyed && selectedLibrary == current) {
                                showNativeLoaderResult(result)
                            }
                        }
                    },
                    onFailure = { error ->
                        setSuccessDetail(error.message ?: "Native command could not be created.")
                        loginButton.isEnabled = true
                    }
                )
            }
        }
    }

    private fun showNativeLoaderResult(result: CommandRunner.ExecutionResult) {
        loginButton.isEnabled = true
        val message = when {
            result.timedOut -> "Native loader timed out. No module load was confirmed."
            result.error != null -> "Native loader failed: " + result.error
            result.exitCode != 0 -> "Native loader exited with code " + result.exitCode
            else -> "Native loader exited successfully, but the module load is unverified."
        }
        setSuccessDetail(message)
        loginButton.text = "Retry loader"
    }

    private fun launchGame(packageName: String): Boolean {
        return try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                startActivity(intent)
                true
            } else {
                Toast.makeText(this, "Game not installed!", Toast.LENGTH_SHORT).show()
                false
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to start game!", Toast.LENGTH_SHORT).show()
            false
        }
    }

    private fun downloadLibraryIfNeeded(
        context: Context,
        url: String,
        libraryFileName: String,
        callback: (Boolean, String?) -> Unit
    ) {
        val outputFile = File(context.cacheDir, libraryFileName)
        lifecycleScope.launch(Dispatchers.IO) {
            val libraryDownloader = LibraryDownloader(context)
            withContext(Dispatchers.Main) {
                showToast("Downloading library...")
                progressBar.visibility = View.VISIBLE
                progressBar.progress = 0
            }
            val downloaded = libraryDownloader.download(url, libraryFileName) { progress ->
                runOnUiThread { progressBar.progress = progress }
            }
            val actualSize = if (downloaded) outputFile.length() else 0L
            val valid = downloaded && actualSize in 4L..Int.MAX_VALUE.toLong()
            val failure = when {
                !downloaded -> libraryDownloader.failureReason ?: "Unable to download the library"
                !valid -> "Downloaded library has an invalid size"
                else -> null
            }
            if (valid) remoteLibrarySize = actualSize.toInt()
            withContext(Dispatchers.Main) {
                if (::progressBar.isInitialized) progressBar.visibility = View.GONE
                callback(valid, failure)
            }
        }
    }

    private fun updateRootStatus() {
        lifecycleScope.launch(Dispatchers.IO) {
            val isRooted = commandRunner.hasRootAccess()
            withContext(Dispatchers.Main) {
                if (isRooted) {
                    rootStatusView.text = "ROOTED ENVIRONMENT"
                    rootStatusView.setTextColor(Color.GREEN)
                    rootStatusView.visibility = View.VISIBLE
                } else {
                    rootStatusView.visibility = View.GONE
                }
            }
        }
    }

    private fun cleanUp() {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
        LibraryDownloader.cancelNotification(this)
    }

    override fun onStart() {
        super.onStart()
        catalogPoll = lifecycleScope.launch {
            while (true) {
                delay(15000)
                refreshEthnirCatalog()
            }
        }
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        sounds.start()
        greetingClock.start()
        if (::headlineView.isInitialized) headlineView.startRotation()
    }

    override fun onStop() {
        catalogPoll?.cancel()
        catalogPoll = null
        greetingClock.stop()
        sounds.stop()
        if (::headlineView.isInitialized) headlineView.stopRotation()
        themeDialog?.closeImmediately(); themeDialog = null
        (delaySpinner as? ClaySpinner)?.closeChoices()
        (methodSpinner as? ClaySpinner)?.closeChoices()
        themeAnimator?.cancel()
        phaseAnimator?.cancel()
        heroIllustration.settleReaction()
        (radioGroup as LiquidModeGroup).settle()
        (rememberKeyCheck as AnimatedRememberBox).settle()
        InteractionMotion.cancelTree(findViewById(R.id.main_content))
        if (::errorMotion.isInitialized) errorMotion.finish()


        val keptTheme = loaderPreferences.getTheme()
        ShaiPalette.night = if (keptTheme == "midnight") 1f else 0f
        notebookFraction = if (keptTheme == "notebook") 1f else 0f
        lastHandStyle = null
        lastDisplayedSignedIn = null
        updateTheme(if (licenseVerified) 1f else 0f)
        if (!isDrawerOpen) parkLibraryDrawer()
        super.onStop()
        if (isFinishing) {
            cleanUp()
        }
    }

    override fun onDestroy() {
        phaseAnimator?.cancel()
        if (::headlineView.isInitialized) headlineView.release()
        sounds.stop()
        greetingClock.stop()
        super.onDestroy()
        cleanUp()
    }
}
