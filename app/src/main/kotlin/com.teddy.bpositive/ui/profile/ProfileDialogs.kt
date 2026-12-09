package com.teddy.bpositive.ui.profile

import android.net.Uri
import com.teddy.bpositive.data.ProfileCustomizationApi
import com.teddy.bpositive.ui.dialogs.ProfileEditorDialog
import com.teddy.bpositive.ui.dialogs.ProfileImageCropDialog
import androidx.compose.runtime.Composable

@Composable
fun ProfileDialogs(
    showProfileDialog: Boolean,
    fullName: String,
    username: String,
    bio: String,
    avatarUrl: String,
    customization: ProfileCustomizationApi.Customization,
    onCustomizationChange: (ProfileCustomizationApi.Customization) -> Unit,
    email: String,
    createdAt: String,
    isSaving: Boolean,
    canSave: Boolean,
    onFullNameChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onBioChange: (String) -> Unit,
    onAvatarUrlChange: (String) -> Unit,
    isUploadingImage: Boolean,
    imageUploadStatus: String,
    onPickImage: () -> Unit,
    onPickCoverImage: () -> Unit,
    onDismissProfile: () -> Unit,
    onSaveProfile: () -> Unit,
    showProfileCropDialog: Boolean,
    profileCropUri: Uri?,
    profileCropPurpose: String,
    onDismissCrop: () -> Unit,
    onCropped: (Uri) -> Unit
) {
    if (showProfileDialog) {
        ProfileEditorDialog(
            fullName = fullName,
            username = username,
            bio = bio,
            avatarUrl = avatarUrl,
            customization = customization,
            onCustomizationChange = onCustomizationChange,
            email = email,
            createdAt = createdAt,
            isSaving = isSaving,
            canSave = canSave,
            onFullNameChange = onFullNameChange,
            onUsernameChange = onUsernameChange,
            onBioChange = onBioChange,
            onAvatarUrlChange = onAvatarUrlChange,
            isUploadingImage = isUploadingImage,
            imageUploadStatus = imageUploadStatus,
            onPickImage = onPickImage,
            onPickCoverImage = onPickCoverImage,
            onDismiss = onDismissProfile,
            onSave = onSaveProfile
        )
    }

    if (showProfileCropDialog && profileCropUri != null) {
        ProfileImageCropDialog(
            imageUri = profileCropUri,
            isCover = profileCropPurpose == "cover",
            onDismiss = onDismissCrop,
            onCropped = onCropped
        )
    }
}
