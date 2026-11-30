package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.SchoolChatBrandBadge
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldLight
import com.example.ui.theme.EmeraldPrimary

@Composable
fun PortalLoginScreen(
  identifier: String,
  onIdentifierChange: (String) -> Unit,
  password: String,
  onPasswordChange: (String) -> Unit,
  isLoading: Boolean,
  errorMessage: String?,
  onLoginClick: () -> Unit,
  showGoogleFallbackAction: Boolean = false,
  onGoogleFallbackClick: () -> Unit = {},
) {
  var showPassword by remember { mutableStateOf(false) }

  val passwordFocus = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current

  fun triggerLogin() {
    if (isLoading) return
    keyboardController?.hide()
    onLoginClick()
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .navigationBarsPadding()
        .imePadding(),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Emerald Gradient Hero Header
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(240.dp)
            .background(
              Brush.linearGradient(
                colors = listOf(EmeraldDark, EmeraldPrimary, EmeraldLight),
              )
            ),
      ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawCircle(
            color = Color.White.copy(alpha = 0.08f),
            radius = size.minDimension * 0.45f,
            center = Offset(size.width * 0.88f, size.height * 0.18f),
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = size.minDimension * 0.32f,
            center = Offset(size.width * 0.12f, size.height * 0.82f),
          )
        }

        Column(
          modifier =
            Modifier.fillMaxSize()
              .statusBarsPadding()
              .padding(horizontal = 22.dp, vertical = 18.dp),
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            SchoolChatBrandBadge(size = 42.dp)
            Column {
              Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Text(
                text = stringResource(R.string.tagline_school_chat),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.82f),
              )
            }
          }

          Column(
            modifier = Modifier.padding(bottom = 34.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = stringResource(R.string.portal_login_title),
              style = MaterialTheme.typography.headlineMedium,
              fontWeight = FontWeight.Bold,
              color = Color.White,
            )
            Text(
              text = stringResource(R.string.portal_login_subtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = Color.White.copy(alpha = 0.88f),
            )
          }
        }
      }

      // Single Professional School Login Card
      Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier =
          Modifier.fillMaxWidth()
            .widthIn(max = 460.dp)
            .padding(horizontal = 20.dp)
            .offset(y = (-28).dp),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primaryContainer,
              modifier = Modifier.size(48.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.img_school_chat_logo),
                contentDescription = "School Chat emblem",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(6.dp).clip(CircleShape),
              )
            }
            Column {
              Text(
                text = stringResource(R.string.portal_account_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = stringResource(R.string.portal_account_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          OutlinedTextField(
            value = identifier,
            onValueChange = onIdentifierChange,
            label = { Text(stringResource(R.string.email_or_phone_label)) },
            placeholder = { Text("email@school.edu or phone number") },
            leadingIcon = {
              Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            singleLine = true,
            enabled = !isLoading,
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Next,
              ),
            keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
            shape = RoundedCornerShape(16.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
              ),
            modifier = Modifier.fillMaxWidth().testTag("portal_email_input"),
          )

          OutlinedTextField(
            value = password,
            onValueChange = onPasswordChange,
            label = { Text(stringResource(R.string.password_label)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
              )
            },
            trailingIcon = {
              IconButton(
                onClick = { showPassword = !showPassword },
                modifier = Modifier.testTag("toggle_password_visibility"),
              ) {
                Icon(
                  imageVector =
                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                  contentDescription = if (showPassword) "Hide password" else "Show password",
                )
              }
            },
            visualTransformation =
              if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            enabled = !isLoading,
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
              ),
            keyboardActions = KeyboardActions(onDone = { triggerLogin() }),
            shape = RoundedCornerShape(16.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
              ),
            modifier =
              Modifier.fillMaxWidth()
                .focusRequester(passwordFocus)
                .testTag("portal_password_input"),
          )

          if (!errorMessage.isNullOrBlank()) {
            Surface(
              color = MaterialTheme.colorScheme.errorContainer,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = errorMessage,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
                if (showGoogleFallbackAction) {
                  TextButton(
                    onClick = onGoogleFallbackClick,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("google_sign_in_button"),
                  ) {
                    Text(
                      text = stringResource(R.string.sign_in_with_google),
                      fontWeight = FontWeight.SemiBold,
                    )
                  }
                }
              }
            }
          }

          Button(
            onClick = { triggerLogin() },
            enabled = !isLoading,
            shape = RoundedCornerShape(16.dp),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
            modifier =
              Modifier.fillMaxWidth()
                .height(56.dp)
                .testTag("portal_login_button"),
          ) {
            if (isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.5.dp,
              )
            } else {
              Text(
                text = stringResource(R.string.login_button),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      Row(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.VerifiedUser,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = stringResource(R.string.portal_footer_security),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Spacer(modifier = Modifier.height(20.dp))
    }
  }
}
