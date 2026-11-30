package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import com.example.security.PasswordHasher
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.PermissionEvaluator
import com.example.data.model.SchoolClass
import com.example.data.model.StudentMember
import com.example.data.model.UiState
import com.example.data.model.UserRole
import com.example.ui.components.InitialsAvatar
import com.example.ui.components.StudentPermissionsDialog
import com.example.viewmodel.SchoolChatViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassDetailScreen(
  classId: String,
  viewModel: SchoolChatViewModel,
  onBack: () -> Unit,
  onOpenChat: (String) -> Unit,
) {
  DisposableEffect(classId) {
    viewModel.setActiveClass(classId)
    onDispose { }
  }

  val session by viewModel.portalSession.collectAsStateWithLifecycle()
  val classesState by viewModel.classesState.collectAsStateWithLifecycle()
  val studentsState by viewModel.activeStudentsState.collectAsStateWithLifecycle()
  val allStudentsState by viewModel.allStudentsState.collectAsStateWithLifecycle()
  val adminsState by viewModel.adminsState.collectAsStateWithLifecycle()
  val permissions by viewModel.permissionsState.collectAsStateWithLifecycle()
  val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
  val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var showAddStudentDialog by remember { mutableStateOf(false) }
  var studentToEdit by remember { mutableStateOf<StudentMember?>(null) }
  var studentToRemove by remember { mutableStateOf<StudentMember?>(null) }
  var studentForPermissions by remember { mutableStateOf<StudentMember?>(null) }
  var showDeleteClassDialog by remember { mutableStateOf(false) }

  val schoolClass: SchoolClass? =
    (classesState as? UiState.Success)?.data?.firstOrNull { it.id == classId }
  val adminsList = (adminsState as? UiState.Success)?.data.orEmpty()
  val allStudentsList = (allStudentsState as? UiState.Success)?.data.orEmpty()
  val capabilities =
    remember(session, classId, permissions, adminsList, allStudentsList, allStudentsState) {
      PermissionEvaluator.evaluateChat(
        session = session,
        classId = classId,
        permissions = permissions,
        admins = adminsList,
        students = allStudentsList,
        isStudentRosterReady = allStudentsState is UiState.Success,
      )
    }
  val isStudent = session?.role == UserRole.STUDENT
  val isSuperAdmin = session?.role == UserRole.SUPER_ADMIN
  val isCircular = classId == SchoolClass.ALL_CLASSES_ID
  val canManageStudents = capabilities.canManageStudents && !isCircular
  val canDeleteClass =
    (isSuperAdmin || session?.role == UserRole.ADMIN) &&
      schoolClass != null &&
      !isCircular

  LaunchedEffect(actionMessage) {
    val msg = actionMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearActionMessage()
    }
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = schoolClass?.name ?: "Class Roster",
              style = MaterialTheme.typography.titleLarge,
            )
            if (schoolClass != null && schoolClass.section.isNotBlank()) {
              Text(
                text = schoolClass.section,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("class_detail_back_button")) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = stringResource(R.string.back_desc),
              tint = MaterialTheme.colorScheme.onPrimary,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { onOpenChat(classId) },
            modifier = Modifier.testTag("class_detail_chat_icon"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Chat,
              contentDescription = stringResource(R.string.open_chat),
              tint = MaterialTheme.colorScheme.onPrimary,
            )
          }
          if (canDeleteClass) {
            IconButton(
              onClick = { showDeleteClassDialog = true },
              modifier = Modifier.testTag("class_detail_delete_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.delete_class_desc),
                tint = MaterialTheme.colorScheme.onPrimary,
              )
            }
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      )
    },
    floatingActionButton = {
      if (schoolClass != null && canManageStudents) {
        FloatingActionButton(
          onClick = { showAddStudentDialog = true },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("fab_add_student"),
        ) {
          Icon(Icons.Filled.PersonAdd, contentDescription = stringResource(R.string.add_student))
        }
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      if (schoolClass != null) {
        Card(
          colors =
            CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.secondaryContainer,
            ),
          shape = RoundedCornerShape(18.dp),
          modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              InitialsAvatar(name = schoolClass.name, size = 48.dp, isGroup = true)
              Spacer(modifier = Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = schoolClass.name,
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text =
                    schoolClass.description.ifBlank {
                      if (isCircular) "Managed by School Admin"
                      else "Class student roster & group chat"
                    },
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                )
              }
            }
            if (!capabilities.canManageStudents && !isCircular) {
              Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().testTag("student_management_restricted_banner"),
              ) {
                Text(
                  text = stringResource(R.string.student_management_restricted_notice),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              if (canManageStudents) {
                Button(
                  onClick = { showAddStudentDialog = true },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.weight(1f).height(48.dp).testTag("add_student_button"),
                ) {
                  Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(stringResource(R.string.add_student))
                }
              }
              Button(
                onClick = { onOpenChat(classId) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("open_class_chat_button"),
              ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.open_chat))
              }
            }
          }
        }
      }

      if (isCircular) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Text(
            text = "Managed by School Admin. Circular is for school-wide announcements.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val rosterCountText =
          when (val s = studentsState) {
            is UiState.Success -> "Enrolled Students (${s.data.size})"
            else -> "Enrolled Students"
          }
        Text(
          text = rosterCountText,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        when (val state = studentsState) {
        UiState.Loading ->
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        is UiState.Error ->
          Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(text = state.message, color = MaterialTheme.colorScheme.error)
          }
        is UiState.Success -> {
          val students = state.data
          if (students.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
              Text(
                text = "No students in this class yet. Tap Add Student to enroll a student with their name, email address, and password.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            LazyColumn(
              modifier = Modifier.fillMaxSize(),
              contentPadding = PaddingValues(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              items(students, key = { it.id }) { student ->
                StudentRosterCard(
                  student = student,
                  showClassBadge = classId == SchoolClass.ALL_CLASSES_ID,
                  showContact = !isStudent,
                  isSuperAdmin = isSuperAdmin,
                  canManageStudents = canManageStudents,
                  onPermissions = { studentForPermissions = student },
                  onEdit = { studentToEdit = student },
                  onRemove = { studentToRemove = student },
                )
              }
            }
          }
        }
      }
      }
    }
  }

  val pendingEditStudent = studentToEdit
  if (pendingEditStudent != null) {
    var editDialogError by remember(pendingEditStudent.id) { mutableStateOf<String?>(null) }
    EditStudentDialog(
      student = pendingEditStudent,
      isSaving = isMutating,
      externalError = editDialogError,
      onClearError = { editDialogError = null },
      onDismiss = { if (!isMutating) studentToEdit = null },
      onSave = { name, email, phone, newPassword ->
        editDialogError = null
        viewModel.updateStudent(
          student = pendingEditStudent,
          studentName = name,
          studentEmail = email,
          studentPhone = phone,
          newPassword = newPassword,
          onError = { err -> editDialogError = err },
        ) { success ->
          if (success) {
            studentToEdit = null
          }
        }
      },
    )
  }

  val pendingRemoveStudent = studentToRemove
  if (pendingRemoveStudent != null) {
    AlertDialog(
      onDismissRequest = { studentToRemove = null },
      icon = {
        Icon(
          imageVector = Icons.Filled.DeleteOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
        )
      },
      title = { Text(stringResource(R.string.remove_student_title)) },
      text = {
        val contact = pendingRemoveStudent.email.ifBlank { pendingRemoveStudent.phone }
        Text(
          text =
            "Remove ${pendingRemoveStudent.name} ($contact) from ${schoolClass?.name ?: "this class"}? They will no longer be able to view messages in this class.",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.removeStudentFromClass(pendingRemoveStudent)
            studentToRemove = null
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("confirm_remove_student_button"),
        ) {
          Text(stringResource(R.string.remove_student_action))
        }
      },
      dismissButton = {
        TextButton(onClick = { studentToRemove = null }) {
          Text(stringResource(R.string.cancel_button))
        }
      },
    )
  }

  if (showAddStudentDialog && schoolClass != null) {
    var dialogError by remember { mutableStateOf<String?>(null) }
    val allClassesList = (classesState as? UiState.Success)?.data.orEmpty()
    val selectableClasses =
      if (classId == SchoolClass.ALL_CLASSES_ID) {
        allClassesList.filter { it.id != SchoolClass.ALL_CLASSES_ID }.ifEmpty { listOf(schoolClass) }
      } else {
        listOf(schoolClass)
      }
    AddStudentDialog(
      defaultTargetClass = selectableClasses.first(),
      selectableClasses = if (classId == SchoolClass.ALL_CLASSES_ID) selectableClasses else emptyList(),
      isSaving = isMutating,
      externalError = dialogError,
      onClearError = { dialogError = null },
      onDismiss = { showAddStudentDialog = false },
      onSave = { targetClass, name, email, phone, password, keepOpen, onSavedReset ->
        dialogError = null
        viewModel.addStudentToClass(
          schoolClass = targetClass,
          studentName = name,
          studentEmail = email,
          studentPassword = password,
          studentPhone = phone,
          onError = { err -> dialogError = err },
        ) { success ->
          if (success) {
            if (keepOpen) {
              onSavedReset()
            } else {
              showAddStudentDialog = false
            }
          }
        }
      },
    )
  }

  if (showDeleteClassDialog && schoolClass != null) {
    AlertDialog(
      onDismissRequest = { if (!isMutating) showDeleteClassDialog = false },
      icon = {
        Icon(
          imageVector = Icons.Filled.DeleteOutline,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.error,
        )
      },
      title = { Text(stringResource(R.string.delete_class_title)) },
      text = {
        val countNote =
          if (schoolClass.studentCount > 0) {
            "Its ${schoolClass.studentCount} enrolled student(s) and all chat messages in this class will also be permanently deleted."
          } else {
            "All chat messages in this class will also be permanently deleted."
          }
        Text(
          text = "Delete \"${schoolClass.name}\"? $countNote",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.deleteClass(schoolClass) { success ->
              if (success) {
                showDeleteClassDialog = false
                onBack()
              }
            }
          },
          enabled = !isMutating,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.error,
              contentColor = MaterialTheme.colorScheme.onError,
            ),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("confirm_delete_class_detail_button"),
        ) {
          Text(stringResource(R.string.delete_class_action))
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeleteClassDialog = false }, enabled = !isMutating) {
          Text(stringResource(R.string.cancel_button))
        }
      },
    )
  }
  val targetStudentPerm = studentForPermissions
  if (targetStudentPerm != null && isSuperAdmin) {
    StudentPermissionsDialog(
      student = targetStudentPerm,
      globalStudentsCanChat = permissions.studentsCanChat,
      isSaving = isMutating,
      onEnableGlobalStudentChat = {
        viewModel.updateSchoolPermissions(permissions.copy(studentsCanChat = true))
      },
      onDismiss = { if (!isMutating) studentForPermissions = null },
      onSave = { canMsg, canVoice ->
        viewModel.updateStudentPermissions(
          student = targetStudentPerm,
          canSendMessages = canMsg,
          canSendVoice = canVoice,
        ) { success ->
          if (success) studentForPermissions = null
        }
      },
    )
  }
}

@Composable
private fun StudentRosterCard(
  student: StudentMember,
  showClassBadge: Boolean,
  showContact: Boolean,
  isSuperAdmin: Boolean,
  canManageStudents: Boolean,
  onPermissions: () -> Unit,
  onEdit: () -> Unit,
  onRemove: () -> Unit,
) {
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    shape = RoundedCornerShape(14.dp),
    modifier = Modifier.fillMaxWidth().testTag("student_card_${student.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      InitialsAvatar(name = student.name, size = 44.dp)
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = student.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        val contactParts =
          if (showContact) listOf(student.email, student.phone).filter { it.isNotBlank() }
          else emptyList()
        val contactLabel = contactParts.joinToString(" • ")
        val subtitle =
          if (showClassBadge && student.className.isNotBlank()) {
            listOf(student.className, contactLabel).filter { it.isNotBlank() }.joinToString(" • ")
          } else {
            contactLabel
          }
        if (subtitle.isNotBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (isSuperAdmin || !student.canSendMessages || !student.canSendVoice) {
          val msgLabel = if (student.canSendMessages) "Chat ON" else "Chat OFF"
          val voiceLabel = if (student.canSendMessages && student.canSendVoice) "Voice ON" else "Voice OFF"
          Text(
            text = "$msgLabel • $voiceLabel",
            style = MaterialTheme.typography.labelSmall,
            color =
              if (student.canSendMessages) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.error,
          )
        }
      }
      if (isSuperAdmin) {
        IconButton(
          onClick = onPermissions,
          modifier = Modifier.testTag("student_permissions_button_${student.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.Tune,
            contentDescription = "Chat permissions for ${student.name}",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
      if (canManageStudents) {
        IconButton(
          onClick = onEdit,
          modifier = Modifier.testTag("edit_student_button_${student.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.Edit,
            contentDescription = "Edit ${student.name}",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
        IconButton(
          onClick = onRemove,
          modifier = Modifier.testTag("remove_student_button_${student.id}"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = "Remove ${student.name}",
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}

@Composable
private fun AddStudentDialog(
  defaultTargetClass: SchoolClass,
  selectableClasses: List<SchoolClass>,
  isSaving: Boolean,
  externalError: String?,
  onClearError: () -> Unit,
  onDismiss: () -> Unit,
  onSave: (
    targetClass: SchoolClass,
    name: String,
    email: String,
    phone: String,
    password: String,
    keepOpen: Boolean,
    onSavedReset: () -> Unit,
  ) -> Unit,
) {
  var selectedTargetClass by remember(defaultTargetClass.id) { mutableStateOf(defaultTargetClass) }
  var name by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var phone by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var inlineError by remember { mutableStateOf<String?>(null) }
  var savedBanner by remember { mutableStateOf<String?>(null) }

  val nameFocus = remember { FocusRequester() }
  val emailFocus = remember { FocusRequester() }
  val phoneFocus = remember { FocusRequester() }
  val passwordFocus = remember { FocusRequester() }

  LaunchedEffect(Unit) {
    nameFocus.requestFocus()
  }

  fun attemptSubmit(keepOpen: Boolean) {
    val cleanName = name.trim()
    val cleanEmail = email.trim().lowercase()
    val cleanPhone = PasswordHasher.normalizePhone(phone)
    val validationError =
      when {
        cleanName.isBlank() -> "Enter the student's name."
        cleanEmail.isBlank() && cleanPhone.isBlank() ->
          "Enter an email address or phone number for the student."
        cleanEmail.isNotBlank() && (cleanEmail.length < 5 || '@' !in cleanEmail || '.' !in cleanEmail.substringAfter('@')) ->
          "Enter a valid student email address."
        cleanPhone.isNotBlank() && cleanPhone.length < 5 ->
          "Phone number must have at least 5 digits."
        password.length < 4 -> "Password must be at least 4 characters."
        else -> null
      }
    if (validationError != null) {
      inlineError = validationError
      return
    }
    inlineError = null
    savedBanner = null
    onSave(selectedTargetClass, cleanName, cleanEmail, cleanPhone, password, keepOpen) {
      savedBanner = "$cleanName added to ${selectedTargetClass.name}"
      name = ""
      email = ""
      phone = ""
      password = ""
      nameFocus.requestFocus()
    }
  }

  val displayedError = inlineError ?: externalError

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = { Text("Add Student to ${selectedTargetClass.name}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selectableClasses.size > 1) {
          Text(
            text = "Select Class",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            selectableClasses.forEach { cls ->
              FilterChip(
                selected = selectedTargetClass.id == cls.id,
                onClick = { selectedTargetClass = cls },
                label = { Text(cls.name) },
              )
            }
          }
        }
        if (!savedBanner.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = savedBanner!!,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
        if (!displayedError.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = displayedError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            inlineError = null
            onClearError()
          },
          label = { Text(stringResource(R.string.student_name_label)) },
          leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.Words,
              imeAction = ImeAction.Next,
            ),
          keyboardActions = KeyboardActions(onNext = { emailFocus.requestFocus() }),
          modifier = Modifier.fillMaxWidth().focusRequester(nameFocus).testTag("student_name_input"),
        )
        OutlinedTextField(
          value = email,
          onValueChange = {
            email = it
            inlineError = null
            onClearError()
          },
          label = { Text(stringResource(R.string.student_email_label)) },
          placeholder = { Text("student@school.edu") },
          leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Email,
              imeAction = ImeAction.Next,
            ),
          keyboardActions = KeyboardActions(onNext = { phoneFocus.requestFocus() }),
          modifier = Modifier.fillMaxWidth().focusRequester(emailFocus).testTag("student_email_input"),
        )
        OutlinedTextField(
          value = phone,
          onValueChange = {
            phone = it
            inlineError = null
            onClearError()
          },
          label = { Text("Phone Number (Optional)") },
          placeholder = { Text("e.g. 9876543210") },
          leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Phone,
              imeAction = ImeAction.Next,
            ),
          keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
          modifier = Modifier.fillMaxWidth().focusRequester(phoneFocus).testTag("student_phone_input"),
        )
        OutlinedTextField(
          value = password,
          onValueChange = {
            password = it
            inlineError = null
            onClearError()
          },
          label = { Text(stringResource(R.string.password_label)) },
          leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Password,
              imeAction = ImeAction.Done,
            ),
          keyboardActions = KeyboardActions(onDone = { if (!isSaving) attemptSubmit(keepOpen = false) }),
          modifier =
            Modifier.fillMaxWidth().focusRequester(passwordFocus).testTag("student_password_input"),
        )
      }
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(
          onClick = { attemptSubmit(keepOpen = true) },
          enabled = !isSaving,
          modifier = Modifier.testTag("save_and_next_student_button"),
        ) {
          Text("Save & Next")
        }
        Button(
          onClick = { attemptSubmit(keepOpen = false) },
          enabled = !isSaving,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.testTag("save_student_button"),
        ) {
          if (isSaving) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
            )
          } else {
            Text(stringResource(R.string.save_button))
          }
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSaving) {
        Text(stringResource(R.string.cancel_button))
      }
    },
  )
}

@Composable
private fun EditStudentDialog(
  student: StudentMember,
  isSaving: Boolean,
  externalError: String?,
  onClearError: () -> Unit,
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    email: String,
    phone: String,
    newPassword: String,
  ) -> Unit,
) {
  var name by remember(student.id) { mutableStateOf(student.name) }
  var email by remember(student.id) { mutableStateOf(student.email) }
  var phone by remember(student.id) { mutableStateOf(student.phone) }
  var newPassword by remember(student.id) { mutableStateOf("") }
  var inlineError by remember(student.id) { mutableStateOf<String?>(null) }

  val nameFocus = remember { FocusRequester() }
  val emailFocus = remember { FocusRequester() }
  val phoneFocus = remember { FocusRequester() }
  val passwordFocus = remember { FocusRequester() }

  fun attemptSubmit() {
    val cleanName = name.trim()
    val cleanEmail = email.trim().lowercase()
    val cleanPhone = PasswordHasher.normalizePhone(phone)
    val validationError =
      when {
        cleanName.isBlank() -> "Enter the student's name."
        cleanEmail.isBlank() && cleanPhone.isBlank() ->
          "Enter an email address or phone number for the student."
        cleanEmail.isNotBlank() && (cleanEmail.length < 5 || '@' !in cleanEmail || '.' !in cleanEmail.substringAfter('@')) ->
          "Enter a valid student email address."
        cleanPhone.isNotBlank() && cleanPhone.length < 5 ->
          "Phone number must have at least 5 digits."
        newPassword.isNotBlank() && newPassword.length < 4 ->
          "New password must be at least 4 characters."
        else -> null
      }
    if (validationError != null) {
      inlineError = validationError
      return
    }
    inlineError = null
    onSave(cleanName, cleanEmail, cleanPhone, newPassword)
  }

  val displayedError = inlineError ?: externalError

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = {
      Column {
        Text(stringResource(R.string.edit_student_title))
        if (student.className.isNotBlank()) {
          Text(
            text = student.className,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (!displayedError.isNullOrBlank()) {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = displayedError,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onErrorContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            inlineError = null
            onClearError()
          },
          label = { Text(stringResource(R.string.student_name_label)) },
          leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.Words,
              imeAction = ImeAction.Next,
            ),
          keyboardActions = KeyboardActions(onNext = { emailFocus.requestFocus() }),
          modifier = Modifier.fillMaxWidth().focusRequester(nameFocus).testTag("edit_student_name_input"),
        )
        OutlinedTextField(
          value = email,
          onValueChange = {
            email = it
            inlineError = null
            onClearError()
          },
          label = { Text(stringResource(R.string.student_email_label)) },
          placeholder = { Text("student@school.edu") },
          leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Email,
              imeAction = ImeAction.Next,
            ),
          keyboardActions = KeyboardActions(onNext = { phoneFocus.requestFocus() }),
          modifier = Modifier.fillMaxWidth().focusRequester(emailFocus).testTag("edit_student_email_input"),
        )
        OutlinedTextField(
          value = phone,
          onValueChange = {
            phone = it
            inlineError = null
            onClearError()
          },
          label = { Text(stringResource(R.string.student_phone_label)) },
          placeholder = { Text("e.g. 9876543210") },
          leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Phone,
              imeAction = ImeAction.Next,
            ),
          keyboardActions = KeyboardActions(onNext = { passwordFocus.requestFocus() }),
          modifier = Modifier.fillMaxWidth().focusRequester(phoneFocus).testTag("edit_student_phone_input"),
        )
        OutlinedTextField(
          value = newPassword,
          onValueChange = {
            newPassword = it
            inlineError = null
            onClearError()
          },
          label = { Text(stringResource(R.string.new_password_optional_label)) },
          placeholder = { Text("Leave blank to keep current") },
          leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Password,
              imeAction = ImeAction.Done,
            ),
          keyboardActions = KeyboardActions(onDone = { if (!isSaving) attemptSubmit() }),
          modifier =
            Modifier.fillMaxWidth().focusRequester(passwordFocus).testTag("edit_student_password_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { attemptSubmit() },
        enabled = !isSaving,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.testTag("save_edit_student_button"),
      ) {
        if (isSaving) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Text(stringResource(R.string.save_button))
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isSaving) {
        Text(stringResource(R.string.cancel_button))
      }
    },
  )
}
