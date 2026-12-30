package com.mda.app.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.mda.app.R
import com.mda.app.ui.components.FigmaShadowStyle
import com.mda.app.ui.components.LabeledInput
import com.mda.app.ui.components.MdaButton
import com.mda.app.ui.components.MdaStatusBanner
import com.mda.app.ui.components.StatusBannerType
import com.mda.app.ui.components.figmaDropShadow

@Composable
fun AuthScreen(
    isSetupMode: Boolean,
    isSubmitting: Boolean,
    error: String?,
    onSubmit: (username: String, password: String) -> Unit,
    onDismissError: () -> Unit,
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    val headline = if (isSetupMode) {
        "Create the only account for your podcast library"
    } else {
        "Log in and\nkeep listening"
    }
    val cardTitle = if (isSetupMode) "Create your account" else "Log in"
    val usernamePlaceholder = if (isSetupMode) "Choose a username" else "Enter your username"
    val passwordPlaceholder = if (isSetupMode) "Create a password" else "Enter your password"
    val submitLabel = if (isSetupMode) "Create account" else "Log in"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Box(modifier = Modifier.padding(4.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ic_mda_logo),
                        contentDescription = "mda",
                        modifier = Modifier.size(40.dp),
                    )
                }

                Text(
                    text = headline,
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            if (!error.isNullOrBlank()) {
                MdaStatusBanner(
                    message = error,
                    type = StatusBannerType.Error,
                    onDismiss = onDismissError,
                )
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .figmaDropShadow(style = FigmaShadowStyle.Xs, radius = 10.dp),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        text = cardTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    LabeledInput(
                        label = "Username",
                        value = username,
                        onValueChange = { username = it },
                        placeholder = usernamePlaceholder,
                        inputModifier = Modifier.testTag("auth_username_input"),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )

                    LabeledInput(
                        label = "Password",
                        value = password,
                        onValueChange = { password = it },
                        placeholder = passwordPlaceholder,
                        inputModifier = Modifier.testTag("auth_password_input"),
                        trailingIconRes = if (passwordVisible) R.drawable.ic_huge_view_off else R.drawable.ic_huge_view,
                        trailingIconContentDescription = if (passwordVisible) "Hide password" else "Show password",
                        onTrailingIconClick = { passwordVisible = !passwordVisible },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )

                    MdaButton(
                        text = if (isSubmitting) "Please wait..." else submitLabel,
                        primary = true,
                        height = 40.dp,
                        radius = 8.dp,
                        enabled = !isSubmitting && username.isNotBlank() && password.isNotBlank(),
                        onClick = { onSubmit(username, password) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun SplashLoadingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_mda_logo),
                contentDescription = "mda",
                modifier = Modifier.size(64.dp),
            )
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    }
}
