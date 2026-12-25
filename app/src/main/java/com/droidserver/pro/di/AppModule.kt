// SPDX-FileCopyrightText: 2026 Emellane
// SPDX-License-Identifier: GPL-3.0-or-later

package com.droidserver.pro.di

import com.droidserver.pro.data.repository.CredentialRepositoryImpl
import com.droidserver.pro.data.repository.ServerConfigRepositoryImpl
import com.droidserver.pro.data.repository.ServerTelemetryRepositoryImpl
import com.droidserver.pro.data.repository.StorageRepositoryImpl
import com.droidserver.pro.domain.repository.CredentialRepository
import com.droidserver.pro.domain.repository.ServerConfigRepository
import com.droidserver.pro.domain.repository.ServerController
import com.droidserver.pro.domain.repository.ServerTelemetryRepository
import com.droidserver.pro.domain.repository.StorageRepository
import com.droidserver.pro.service.ServerControllerImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindConfigRepository(impl: ServerConfigRepositoryImpl): ServerConfigRepository

    @Binds
    @Singleton
    abstract fun bindCredentialRepository(impl: CredentialRepositoryImpl): CredentialRepository

    @Binds
    @Singleton
    abstract fun bindTelemetryRepository(impl: ServerTelemetryRepositoryImpl): ServerTelemetryRepository

    @Binds
    @Singleton
    abstract fun bindStorageRepository(impl: StorageRepositoryImpl): StorageRepository

    @Binds
    @Singleton
    abstract fun bindServerController(impl: ServerControllerImpl): ServerController
}
