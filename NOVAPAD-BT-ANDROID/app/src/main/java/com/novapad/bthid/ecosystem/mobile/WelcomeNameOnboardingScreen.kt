package com.novapad.bthid.ecosystem.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ecosystem.UserProfileRepository
import com.novapad.bthid.ui.theme.NexusShapes

@Composable
fun WelcomeNameOnboardingScreen(
    onContinue: (String) -> Unit
) {
    var nameInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun submit() {
        val (valid, err) = UserProfileRepository.validateName(nameInput)
        if (valid != null) {
            errorText = null
            onContinue(valid)
        } else {
            errorText = err
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        NexusBluePurpleWaveBackground(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .align(Alignment.BottomCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(28.dp))
            NexusInfinityLogo(modifier = Modifier.size(96.dp, 56.dp), strokeWidthDp = 7.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Welcome to NEXUS",
                color = MobileColors.TextPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Your universal device connectivity platform.",
                color = MobileColors.TextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(42.dp))
            Text(
                text = "What should we call you?",
                color = MobileColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = nameInput,
                onValueChange = {
                    if (it.length <= UserProfileRepository.MAX_NAME_LENGTH + 8) {
                        nameInput = it
                        errorText = null
                    }
                },
                placeholder = { Text("Enter your name", color = MobileColors.MutedText) },
                singleLine = true,
                isError = errorText != null,
                shape = NexusShapes.Input,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MobileColors.Cyan,
                    unfocusedBorderColor = MobileColors.Border,
                    errorBorderColor = MobileColors.Error,
                    focusedTextColor = MobileColors.TextPrimary,
                    unfocusedTextColor = MobileColors.TextPrimary,
                    focusedContainerColor = MobileColors.Card,
                    unfocusedContainerColor = MobileColors.Card,
                    cursorColor = MobileColors.Cyan
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth()
            )

            if (errorText != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorText!!,
                    color = MobileColors.Error,
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(22.dp))
            NexusPrimaryButton(
                text = "Continue",
                modifier = Modifier.fillMaxWidth(),
                onClick = { submit() }
            )
            Spacer(Modifier.height(100.dp))
        }
    }
}
