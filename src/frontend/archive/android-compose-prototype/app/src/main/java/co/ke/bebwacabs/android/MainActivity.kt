package co.ke.bebwacabs.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.ke.bebwacabs.android.data.AuthSessionResponse
import co.ke.bebwacabs.android.data.BebwaApi
import co.ke.bebwacabs.android.data.BebwaApiException
import co.ke.bebwacabs.android.data.FareEstimateRequest
import co.ke.bebwacabs.android.data.FareEstimateResponse
import co.ke.bebwacabs.android.data.OtpRequest
import co.ke.bebwacabs.android.data.OtpVerifyRequest
import co.ke.bebwacabs.android.data.RegisterRequest
import co.ke.bebwacabs.android.data.RequestTripRequest
import co.ke.bebwacabs.android.data.SecureTokenStore
import java.util.Locale
import kotlinx.coroutines.launch

private val Ink = Color(0xFF17231F)
private val Green = Color(0xFF147D64)
private val Canvas = Color(0xFFF6F8F5)
private val Muted = Color(0xFF65736C)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Green, background = Canvas, surface = Color.White)) {
                BebwaRiderApp(BebwaApi(BuildConfig.API_BASE_URL))
            }
        }
    }
}

private data class DemoPlace(val name: String, val latitude: Double, val longitude: Double)

private val demoPlaces = listOf(
    DemoPlace("Nairobi CBD", -1.2864, 36.8172),
    DemoPlace("Westlands", -1.2676, 36.8108),
    DemoPlace("Kilimani", -1.2921, 36.7879),
    DemoPlace("JKIA", -1.3192, 36.9278)
)

@Composable
private fun BebwaRiderApp(api: BebwaApi) {
    val context = LocalContext.current
    val tokenStore = remember(context) { SecureTokenStore(context) }
    var token by remember { mutableStateOf(tokenStore.read()) }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    var isRegistration by remember { mutableStateOf(true) }
    var otpRequested by remember { mutableStateOf(false) }
    var pickup by remember { mutableStateOf(demoPlaces[0]) }
    var dropoff by remember { mutableStateOf(demoPlaces[1]) }
    var fare by remember { mutableStateOf<FareEstimateResponse?>(null) }
    var paymentMethod by remember { mutableStateOf("CASH") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun runAction(action: suspend () -> Unit) {
        scope.launch {
            busy = true
            error = null
            message = null
            try {
                action()
            } catch (cause: Exception) {
                error = cause.message?.take(350) ?: "Something went wrong. Please try again."
            } finally {
                busy = false
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Canvas) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("bebwa", color = Green, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("A better way to get there", color = Muted, fontSize = 13.sp)
                }
                if (token != null) {
                    TextButton(onClick = {
                        tokenStore.clear()
                        token = null
                        message = "You have signed out."
                    }) { Text("Sign out") }
                } else {
                    Text("NAIROBI", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE6F2EA)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your city, your ride.", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                    Text("Choose a pickup and destination to preview your fare.", color = Muted, fontSize = 15.sp)
                    Text("Easy booking · Clear fares · Local service", color = Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            SectionTitle("Plan your ride", "Route preview")
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlacePicker("Pickup", pickup) { pickup = it; fare = null }
                    PlacePicker("Drop-off", dropoff) { dropoff = it; fare = null }
                    Text("Demo Nairobi locations for this first build. Map search and live pickup selection come next.", color = Muted, fontSize = 12.sp)
                    Button(
                        enabled = !busy && pickup != dropoff,
                        onClick = {
                            runAction {
                                fare = api.estimateFare(
                                    FareEstimateRequest(pickup.latitude, pickup.longitude, dropoff.latitude, dropoff.longitude)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(15.dp)
                    ) {
                        Text(if (busy) "Working…" else "Get fare estimate", fontWeight = FontWeight.Bold)
                    }

                    fare?.let { quote ->
                        HorizontalRule()
                        Text("Estimated fare", color = Muted, fontSize = 13.sp)
                        Text("KES ${formatKes(quote.totalFareMinor)}", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text("${quote.distanceMeters / 1000.0} km  ·  ${quote.durationSeconds / 60} min", color = Muted, fontSize = 14.sp)
                        if (quote.isApproximate) {
                            Text("Approximate route estimate. The final fare can change when a road-routing provider is configured.", color = Color(0xFF77560E), fontSize = 12.sp)
                        }
                        Text("Payment", color = Ink, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("CASH", "MPESA").forEach { option ->
                                if (paymentMethod == option) {
                                    Button(onClick = { paymentMethod = option }, contentPadding = ButtonDefaults.ContentPadding) { Text(option) }
                                } else {
                                    OutlinedButton(onClick = { paymentMethod = option }) { Text(option) }
                                }
                            }
                        }
                        if (token == null) {
                            Text("Sign in below to request this ride.", color = Muted, fontSize = 13.sp)
                        } else {
                            Button(
                                enabled = !busy,
                                onClick = {
                                    runAction {
                                        val response = api.requestTrip(
                                            RequestTripRequest(
                                                pickupLatitude = pickup.latitude,
                                                pickupLongitude = pickup.longitude,
                                                pickupAddress = pickup.name,
                                                dropoffLatitude = dropoff.latitude,
                                                dropoffLongitude = dropoff.longitude,
                                                dropoffAddress = dropoff.name,
                                                paymentMethod = paymentMethod
                                            ),
                                            token!!
                                        )
                                        message = "Ride request received. $response"
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                                shape = RoundedCornerShape(15.dp)
                            ) { Text(if (busy) "Requesting…" else "Request this ride", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }

            SectionTitle(if (token == null) "Ride with Bebwa" else "Signed in", "Phone verification")
            if (token == null) {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (isRegistration) "Create your rider account" else "Welcome back", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        if (isRegistration && !otpRequested) {
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Full name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone number") },
                            placeholder = { Text("07xx xxx xxx") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            enabled = !otpRequested,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (otpRequested) {
                            OutlinedTextField(
                                value = otp,
                                onValueChange = { otp = it.filter(Char::isDigit).take(8) },
                                label = { Text("Verification code") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                enabled = !busy && otp.isNotBlank(),
                                onClick = {
                                    runAction {
                                        val session: AuthSessionResponse = api.verifyOtp(OtpVerifyRequest(phone.trim(), otp.trim()))
                                        tokenStore.save(session.accessToken)
                                        token = session.accessToken
                                        otpRequested = false
                                        otp = ""
                                        message = "Welcome to Bebwa, ${session.user.fullName}."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(15.dp)
                            ) { Text(if (busy) "Verifying…" else "Verify and continue") }
                            TextButton(onClick = { otpRequested = false; otp = "" }) { Text("Change phone number") }
                        } else {
                            Button(
                                enabled = !busy && phone.isNotBlank() && (!isRegistration || fullName.isNotBlank()),
                                onClick = {
                                    runAction {
                                        val result = if (isRegistration) {
                                            api.register(RegisterRequest(phone = phone.trim(), fullName = fullName.trim()))
                                        } else {
                                            api.requestOtp(OtpRequest(phone.trim()))
                                        }
                                        otpRequested = true
                                        message = "${result.message} Code expires in ${result.expiresInSeconds / 60} minutes."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(15.dp)
                            ) { Text(if (busy) "Sending code…" else "Send verification code") }
                            TextButton(onClick = { isRegistration = !isRegistration }) {
                                Text(if (isRegistration) "Already registered? Sign in" else "New to Bebwa? Create an account")
                            }
                        }
                        Text("We use a one-time phone code. No password is needed.", color = Muted, fontSize = 12.sp)
                    }
                }
            } else {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Text("Your phone is verified. You can request a ride after getting a fare estimate.", Modifier.padding(18.dp), color = Muted)
                }
            }

            error?.let { NoticeCard(it, isError = true) }
            message?.let { NoticeCard(it, isError = false) }
            Spacer(Modifier.height(12.dp))
            Text("Bebwa Cabs · Rider app preview", color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun SectionTitle(title: String, eyebrow: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(eyebrow.uppercase(), color = Green, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(title, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PlacePicker(label: String, selected: DemoPlace, onSelected: (DemoPlace) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(selected.name, color = Ink, fontSize = 15.sp)
                Text("⌄", color = Green, fontSize = 19.sp)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            demoPlaces.forEach { place ->
                DropdownMenuItem(
                    text = { Text(place.name) },
                    onClick = { onSelected(place); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun HorizontalRule() {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFE8ECE8)))
}

@Composable
private fun NoticeCard(text: String, isError: Boolean) {
    val background = if (isError) Color(0xFFFFE8E5) else Color(0xFFE6F2EA)
    val foreground = if (isError) Color(0xFF8A2E25) else Green
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = background)) {
        Text(text, Modifier.padding(14.dp), color = foreground, fontSize = 13.sp)
    }
}

private fun formatKes(minorUnits: Long): String =
    String.format(Locale("en", "KE"), "%,.2f", minorUnits / 100.0)
