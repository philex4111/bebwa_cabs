package co.ke.bebwacabs.services

import io.ktor.server.application.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration

/** Periodically checks stale Daraja requests without treating a query success as proof of settlement. */
fun Application.startMpesaReconciliationWorker(
    service: MpesaService,
    interval: Duration = Duration.ofSeconds(60),
    age: Duration = Duration.ofMinutes(2),
    batchSize: Int = 50
) {
    require(!interval.isNegative && !interval.isZero)
    require(!age.isNegative && !age.isZero)
    require(batchSize in 1..500)

    val applicationLog = this.log
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val job = scope.launch {
        while (true) {
            try {
                service.reconcileStalePayments(batchSize, age)
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                applicationLog.error("M-Pesa reconciliation batch failed", cause)
            }
            delay(interval.toMillis())
        }
    }
    monitor.subscribe(ApplicationStopping) { job.cancel() }
}
