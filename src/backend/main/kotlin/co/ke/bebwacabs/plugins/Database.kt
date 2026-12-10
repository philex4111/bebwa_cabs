package co.ke.bebwacabs.plugins

import co.ke.bebwacabs.models.Drivers
import co.ke.bebwacabs.models.OtpCodes
import co.ke.bebwacabs.models.OtpRequestLimits
import co.ke.bebwacabs.models.ScheduledTrips
import co.ke.bebwacabs.models.TripEvents
import co.ke.bebwacabs.models.TripPaymentAttempts
import co.ke.bebwacabs.models.Trips
import co.ke.bebwacabs.models.Users
import co.ke.bebwacabs.models.Vehicles
import co.ke.bebwacabs.models.WalletLedger
import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import io.ktor.server.application.*
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.transactions.transaction

fun Application.configureDatabase(): Database {
    val dbUrl = System.getenv("DB_URL") ?: System.getProperty("DB_URL")
        ?: environment.config.propertyOrNull("db.url")?.getString()
        ?: "jdbc:h2:mem:bebwa;DB_CLOSE_DELAY=-1;MODE=MYSQL"
    val dbUser = System.getenv("DB_USER") ?: System.getProperty("DB_USER")
        ?: environment.config.propertyOrNull("db.user")?.getString() ?: "sa"
    val dbPassword = System.getenv("DB_PASSWORD") ?: System.getProperty("DB_PASSWORD")
        ?: environment.config.propertyOrNull("db.password")?.getString() ?: ""

    val config = HikariConfig().apply {
        jdbcUrl = dbUrl
        username = dbUser
        password = dbPassword
        maximumPoolSize = 10
        isAutoCommit = false
        transactionIsolation = "TRANSACTION_REPEATABLE_READ"
        validate()
    }

    val dataSource = HikariDataSource(config)
    val database = Database.connect(dataSource)

    // H2 is a disposable local-development database. PostgreSQL schemas are
    // managed by versioned migrations, never changed implicitly at app startup.
    if (dbUrl.startsWith("jdbc:h2:", ignoreCase = true)) {
        transaction(database) {
            SchemaUtils.create(Users, Drivers, Vehicles, Trips, TripEvents, TripPaymentAttempts, WalletLedger, ScheduledTrips, OtpCodes, OtpRequestLimits)
        }
    } else {
        log.info("Skipping automatic schema creation for PostgreSQL; apply database migrations separately")
    }

    log.info("Database connected")

    monitor.subscribe(ApplicationStopping) {
        dataSource.close()
        log.info("Database connection closed")
    }

    return database
}
