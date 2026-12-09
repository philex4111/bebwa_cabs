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
import co.ke.bebwacabs.services.AuthService
import co.ke.bebwacabs.services.FareEstimateService
import co.ke.bebwacabs.services.OtpService
import co.ke.bebwacabs.services.PhoneNumberNormalizer
import co.ke.bebwacabs.services.UnconfiguredFareTariffProvider
import co.ke.bebwacabs.services.UnconfiguredRoutingProvider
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
import co.ke.bebwacabs.services.UnconfiguredOtpDeliveryGateway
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
    val tokenService = configureAuth()
    val otpService = OtpService(
        otpRepository = ExposedOtpRepository(database),
        deliveryGateway = UnconfiguredOtpDeliveryGateway(),
        otpSecurity = tokenService.createOtpSecurity()
    )
    val authService = AuthService(
        userRepository = ExposedUserRepository(database),
        phoneNumberNormalizer = PhoneNumberNormalizer(),
        otpService = otpService,
        tokenService = tokenService
    )
    install(WebSockets) {
        maxFrameSize = 4_096
    }
    val fareEstimateService = FareEstimateService(
        routingProvider = UnconfiguredRoutingProvider(),
        fareTariffProvider = UnconfiguredFareTariffProvider()
    )
    val ridePinSecurity = tokenService.createRidePinSecurity()
    val tripRepository = ExposedTripRepository(database)
    val tripService = TripService(
        userRepository = ExposedUserRepository(database),
        tripRepository = tripRepository,
        fareEstimateService = fareEstimateService,
        ridePinSecurity = ridePinSecurity
    )
    val dispatchService = DispatchService(tripRepository, ridePinSecurity)
    val driverService = DriverService(
        userRepository = ExposedUserRepository(database),
        driverRepository = ExposedDriverRepository(database),
        piiCipher = (System.getenv("DRIVER_PII_ENCRYPTION_KEY")
            ?: System.getProperty("DRIVER_PII_ENCRYPTION_KEY"))
            ?.takeIf(String::isNotBlank)
            ?.let(::DriverPiiCipher)
    )
    val vehicleService = VehicleService(
        userRepository = ExposedUserRepository(database),
        driverRepository = ExposedDriverRepository(database)
    )
    val driverController = DriverController(driverService)
    val vehicleController = VehicleController(vehicleService)
    val walletRepository = ExposedWalletRepository(database)
    val walletController = WalletController(WalletService(walletRepository))
    val mpesaConfig = DarajaMpesaConfig.fromEnvironment()
        ?: DarajaMpesaConfig(DarajaEnvironment.SANDBOX, "", "", "", "", null)
    val mpesaController = MpesaController(
        MpesaService(
            walletRepository = walletRepository,
            paymentRepository = ExposedTripPaymentRepository(database),
            darajaGateway = DarajaMpesaGateway(mpesaConfig)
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
        driverController = driverController,
        vehicleController = vehicleController,
        adminController = AdminController(driverController, vehicleController)
    )
}
