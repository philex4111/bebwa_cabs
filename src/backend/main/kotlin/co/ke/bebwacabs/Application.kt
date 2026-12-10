package co.ke.bebwacabs

import co.ke.bebwacabs.controllers.AuthController
import co.ke.bebwacabs.controllers.FareEstimateController
import co.ke.bebwacabs.controllers.TripController
import co.ke.bebwacabs.controllers.DriverController
import co.ke.bebwacabs.controllers.VehicleController
import co.ke.bebwacabs.controllers.AdminController
import co.ke.bebwacabs.controllers.DispatchController
import co.ke.bebwacabs.controllers.WalletController
import co.ke.bebwacabs.controllers.MpesaController
import co.ke.bebwacabs.controllers.ScheduledTripController
import co.ke.bebwacabs.plugins.configureAuth
import co.ke.bebwacabs.plugins.configureDatabase
import co.ke.bebwacabs.plugins.configureHTTP
import co.ke.bebwacabs.plugins.configureRouting
import co.ke.bebwacabs.plugins.configureSerialization
import co.ke.bebwacabs.plugins.configureStatusPages
import co.ke.bebwacabs.repositories.ExposedOtpRepository
import co.ke.bebwacabs.repositories.ExposedUserRepository
import co.ke.bebwacabs.repositories.ExposedTripRepository
import co.ke.bebwacabs.repositories.ExposedDriverRepository
import co.ke.bebwacabs.repositories.ExposedWalletRepository
import co.ke.bebwacabs.repositories.ExposedTripPaymentRepository
import co.ke.bebwacabs.repositories.ExposedScheduledTripRepository
import co.ke.bebwacabs.services.AuthService
import co.ke.bebwacabs.services.FareEstimateService
import co.ke.bebwacabs.services.OtpService
import co.ke.bebwacabs.services.PhoneNumberNormalizer
import co.ke.bebwacabs.services.FareConfiguration
import co.ke.bebwacabs.services.TripService
import co.ke.bebwacabs.services.DriverService
import co.ke.bebwacabs.services.DriverPiiCipher
import co.ke.bebwacabs.services.VehicleService
import co.ke.bebwacabs.services.DispatchService
import co.ke.bebwacabs.services.WalletService
import co.ke.bebwacabs.services.MpesaService
import co.ke.bebwacabs.services.DarajaMpesaConfig
import co.ke.bebwacabs.services.DarajaEnvironment
import co.ke.bebwacabs.services.DarajaMpesaGateway
import co.ke.bebwacabs.services.DevelopmentConsoleOtpDeliveryGateway
import co.ke.bebwacabs.services.UnconfiguredOtpDeliveryGateway
import co.ke.bebwacabs.services.ScheduledTripService
import co.ke.bebwacabs.services.startMpesaReconciliationWorker
import co.ke.bebwacabs.services.TripTrackingHub
import co.ke.bebwacabs.services.WebSocketTicketStore
import io.ktor.server.application.*
import io.ktor.server.netty.EngineMain
import io.ktor.server.websocket.WebSockets
import java.io.File

fun main(args: Array<String>) {
    loadLocalEnvironment()
    EngineMain.main(args)
}

/**
 * Makes values in a local .env file available to Ktor's HOCON/YAML configuration
 * when the app is launched directly from IntelliJ or with Gradle.
 *
 * Actual environment variables always take precedence, which keeps deployment
 * configuration unchanged.
 */
private fun loadLocalEnvironment() {
    val envFile = File(".env")
    if (!envFile.isFile) return

    envFile.forEachLine { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith('#')) return@forEachLine

        val separator = line.indexOf('=')
        if (separator <= 0) return@forEachLine

        val key = line.substring(0, separator).trim()
        if (!key.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) return@forEachLine

        val value = line.substring(separator + 1).trim()
            .removeSurrounding("\"")
            .removeSurrounding("'")
        if (System.getenv(key) == null && System.getProperty(key) == null) {
            System.setProperty(key, value)
        }
    }
}

fun Application.module() {
    configureSerialization()
    configureHTTP()
    configureStatusPages()
    val database = configureDatabase()
    val appEnvironment = setting("APP_ENV") ?: if (setting("DB_URL").orEmpty().startsWith("jdbc:h2:")) {
        "development"
    } else {
        "production"
    }
    val tokenService = configureAuth()
    val otpService = OtpService(
        otpRepository = ExposedOtpRepository(database),
        deliveryGateway = createOtpDeliveryGateway(appEnvironment),
        otpSecurity = tokenService.createOtpSecurity()
    )
    val userRepository = ExposedUserRepository(database)
    val driverRepository = ExposedDriverRepository(database)
    val authService = AuthService(
        userRepository = userRepository,
        phoneNumberNormalizer = PhoneNumberNormalizer(),
        otpService = otpService,
        tokenService = tokenService
    )
    install(WebSockets) {
        maxFrameSize = 4_096
    }
    val fareEstimateService = FareEstimateService(
        routingProvider = FareConfiguration.routingProvider(appEnvironment),
        fareTariffProvider = FareConfiguration.tariffProvider()
    )
    val ridePinSecurity = tokenService.createRidePinSecurity()
    val tripRepository = ExposedTripRepository(database)
    val tripService = TripService(
        userRepository = userRepository,
        tripRepository = tripRepository,
        fareEstimateService = fareEstimateService,
        ridePinSecurity = ridePinSecurity
    )
    val dispatchService = DispatchService(tripRepository, ridePinSecurity)
    val driverService = DriverService(
        userRepository = userRepository,
        driverRepository = driverRepository,
        piiCipher = (System.getenv("DRIVER_PII_ENCRYPTION_KEY")
            ?: System.getProperty("DRIVER_PII_ENCRYPTION_KEY"))
            ?.takeIf(String::isNotBlank)
            ?.let(::DriverPiiCipher)
    )
    val vehicleService = VehicleService(
        userRepository = userRepository,
        driverRepository = driverRepository
    )
    val driverController = DriverController(driverService)
    val vehicleController = VehicleController(vehicleService)
    val walletRepository = ExposedWalletRepository(database)
    val walletController = WalletController(WalletService(walletRepository))
    val mpesaConfig = DarajaMpesaConfig.fromEnvironment()
        ?: DarajaMpesaConfig(DarajaEnvironment.SANDBOX, "", "", "", "", null)
    val paymentRepository = ExposedTripPaymentRepository(database)
    val darajaGateway = DarajaMpesaGateway(mpesaConfig)
    val mpesaService = MpesaService(
        walletRepository = walletRepository,
        paymentRepository = paymentRepository,
        darajaGateway = darajaGateway
    )
    val reconciliationSetting = setting("MPESA_RECONCILIATION_ENABLED")
    val reconciliationEnabled = reconciliationSetting?.toBooleanStrictOrNull()
        ?: if (reconciliationSetting == null) false else {
            throw IllegalStateException("MPESA_RECONCILIATION_ENABLED must be true or false")
        }
    if (reconciliationEnabled) {
        darajaGateway.validateReady()
        startMpesaReconciliationWorker(mpesaService)
    }
    val mpesaController = MpesaController(
        mpesaService
    )
    val scheduledTripController = ScheduledTripController(
        ScheduledTripService(
            userRepository = userRepository,
            scheduledTripRepository = ExposedScheduledTripRepository(database),
            fareEstimateService = fareEstimateService,
            ridePinSecurity = ridePinSecurity,
            dispatchLeadMinutes = setting("SCHEDULED_TRIP_DISPATCH_LEAD_MINUTES")?.toLongOrNull()
                ?: if (setting("SCHEDULED_TRIP_DISPATCH_LEAD_MINUTES") == null) 15L else {
                    throw IllegalStateException("SCHEDULED_TRIP_DISPATCH_LEAD_MINUTES must be an integer")
                }
        )
    )
    configureRouting(
        database = database,
        authController = AuthController(authService),
        fareEstimateController = FareEstimateController(fareEstimateService),
        tripController = TripController(tripService),
        dispatchController = DispatchController(dispatchService),
        walletController = walletController,
        mpesaController = mpesaController,
        scheduledTripController = scheduledTripController,
        driverController = driverController,
        vehicleController = vehicleController,
        adminController = AdminController(driverController, vehicleController),
        tripRepository = tripRepository,
        tripTrackingHub = TripTrackingHub(),
        driverService = driverService,
        webSocketTicketStore = WebSocketTicketStore()
    )
}

private fun createOtpDeliveryGateway(appEnvironment: String) = when (
    setting("OTP_DELIVERY_MODE")?.trim()?.lowercase().orEmpty()
) {
    "", "disabled" -> UnconfiguredOtpDeliveryGateway()
    "console" -> {
        check(appEnvironment.equals("development", ignoreCase = true)) {
            "OTP_DELIVERY_MODE=console is allowed only when APP_ENV=development"
        }
        val databaseUrl = setting("DB_URL").orEmpty()
        check(databaseUrl.startsWith("jdbc:h2:mem:", ignoreCase = true)) {
            "OTP_DELIVERY_MODE=console requires a local in-memory H2 database"
        }
        check(databaseUrl.split(';').any { it.equals("MODE=MYSQL", ignoreCase = true) }) {
            "Local H2 must use MODE=MYSQL for OTP rate-limit reservation"
        }
        DevelopmentConsoleOtpDeliveryGateway()
    }
    else -> throw IllegalStateException("OTP_DELIVERY_MODE must be disabled or console")
}

private fun setting(name: String): String? = System.getenv(name) ?: System.getProperty(name)
