// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.domain.usecase

import com.droidserver.pro.domain.model.ServerConfig
import com.droidserver.pro.domain.model.SshAuthorizedKey
import com.droidserver.pro.domain.repository.CredentialRepository
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.StorageRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateServerStartupUseCaseTest {

    @Test
    fun `blocks startup when no shared SAF folder is selected`() {
        val configRepo = mockk<ServerConfigRepository> {
            every { configFlow } returns MutableStateFlow(ServerConfig(sftpEnabled = true))
        }
        val credRepo = mockk<CredentialRepository> {
            every { hasPasswordConfiguredFlow } returns MutableStateFlow(true)
            every { authorizedKeysFlow } returns MutableStateFlow(emptyList())
        }
        val storageRepo = mockk<StorageRepository> {
            every { hasValidSharedFolder() } returns false
        }

        val useCase = ValidateServerStartupUseCase(configRepo, credRepo, storageRepo)
        assertTrue(useCase() is StartValidationResult.Blocked)
    }

    @Test
    fun `blocks startup on duplicate ports across enabled protocols`() {
        val configRepo = mockk<ServerConfigRepository> {
            every { configFlow } returns MutableStateFlow(
                ServerConfig(
                    sftpEnabled = true,
                    sftpPort = 2222,
                    ftpsEnabled = true,
                    ftpsPort = 2222,
                    sharedFolderUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
                )
            )
        }
        val credRepo = mockk<CredentialRepository> {
            every { hasPasswordConfiguredFlow } returns MutableStateFlow(true)
            every { authorizedKeysFlow } returns MutableStateFlow(emptyList())
        }
        val storageRepo = mockk<StorageRepository> {
            every { hasValidSharedFolder() } returns true
        }

        val useCase = ValidateServerStartupUseCase(configRepo, credRepo, storageRepo)
        assertTrue(useCase() is StartValidationResult.Blocked)
    }

    @Test
    fun `allows startup when SAF, credentials, and distinct non-root ports are configured`() {
        val configRepo = mockk<ServerConfigRepository> {
            every { configFlow } returns MutableStateFlow(
                ServerConfig(
                    sftpEnabled = true,
                    sftpPort = 2222,
                    sharedFolderUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
                )
            )
        }
        val credRepo = mockk<CredentialRepository> {
            every { hasPasswordConfiguredFlow } returns MutableStateFlow(true)
            every { authorizedKeysFlow } returns MutableStateFlow(emptyList())
        }
        val storageRepo = mockk<StorageRepository> {
            every { hasValidSharedFolder() } returns true
        }

        val useCase = ValidateServerStartupUseCase(configRepo, credRepo, storageRepo)
        assertTrue(useCase() is StartValidationResult.Ready)
    }

    @Test
    fun `allows SFTP public-key-only startup without password configured`() {
        val configRepo = mockk<ServerConfigRepository> {
            every { configFlow } returns MutableStateFlow(
                ServerConfig(
                    sftpEnabled = true,
                    sftpPort = 2222,
                    allowPasswordAuth = false,
                    allowPublicKeyAuth = true,
                    sharedFolderUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
                )
            )
        }
        val dummyKey = SshAuthorizedKey(
            id = "k1",
            label = "PC",
            algorithm = "ssh-ed25519",
            fingerprintSha256 = "SHA256:test",
            publicKeyLine = "ssh-ed25519 AAAA test",
            addedAtMillis = 0L
        )
        val credRepo = mockk<CredentialRepository> {
            every { hasPasswordConfiguredFlow } returns MutableStateFlow(false)
            every { authorizedKeysFlow } returns MutableStateFlow(listOf(dummyKey))
        }
        val storageRepo = mockk<StorageRepository> {
            every { hasValidSharedFolder() } returns true
        }

        val useCase = ValidateServerStartupUseCase(configRepo, credRepo, storageRepo)
        assertTrue(useCase() is StartValidationResult.Ready)
    }

    @Test
    fun `blocks SFTP startup when both password and public key auth are disabled`() {
        val configRepo = mockk<ServerConfigRepository> {
            every { configFlow } returns MutableStateFlow(
                ServerConfig(
                    sftpEnabled = true,
                    sftpPort = 2222,
                    allowPasswordAuth = false,
                    allowPublicKeyAuth = false,
                    sharedFolderUri = "content://com.android.externalstorage.documents/tree/primary%3ADownload"
                )
            )
        }
        val credRepo = mockk<CredentialRepository> {
            every { hasPasswordConfiguredFlow } returns MutableStateFlow(true)
            every { authorizedKeysFlow } returns MutableStateFlow(emptyList())
        }
        val storageRepo = mockk<StorageRepository> {
            every { hasValidSharedFolder() } returns true
        }

        val useCase = ValidateServerStartupUseCase(configRepo, credRepo, storageRepo)
        assertTrue(useCase() is StartValidationResult.Blocked)
    }
}
