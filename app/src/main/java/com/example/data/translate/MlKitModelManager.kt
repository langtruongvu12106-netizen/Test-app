package com.example.data.translate

import com.example.data.model.LanguageModelStatus
import com.example.data.model.SupportedLanguages
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class MlKitModelManager {

    private val modelManager: RemoteModelManager by lazy { RemoteModelManager.getInstance() }

    private val _modelsState = MutableStateFlow(
        SupportedLanguages.offlinePackOptions.map { lang ->
            LanguageModelStatus(
                languageCode = lang.code,
                displayNameVi = lang.displayNameVi,
                displayNameEn = lang.displayNameEn,
                nativeLabel = lang.nativeLabel,
                isDownloaded = false
            )
        }
    )
    val modelsState: StateFlow<List<LanguageModelStatus>> = _modelsState.asStateFlow()

    suspend fun refreshDownloadedModels() {
        val downloadedCodes = runCatching {
            modelManager.getDownloadedModels(TranslateRemoteModel::class.java)
                .awaitResult()
                .map { it.language }
                .toSet()
        }.getOrDefault(emptySet())

        _modelsState.update { current ->
            current.map { item ->
                val mlKitTag = toMlKitLanguage(item.languageCode)
                item.copy(
                    isDownloaded = mlKitTag != null && downloadedCodes.contains(mlKitTag),
                    errorMessage = null
                )
            }
        }
    }

    suspend fun downloadLanguagePack(languageCode: String) {
        val mlKitLang = toMlKitLanguage(languageCode) ?: return
        _modelsState.update { list ->
            list.map {
                if (it.languageCode == languageCode) it.copy(isDownloading = true, errorMessage = null) else it
            }
        }
        runCatching {
            val model = TranslateRemoteModel.Builder(mlKitLang).build()
            val conditions = DownloadConditions.Builder().build()
            modelManager.download(model, conditions).awaitResult()
        }.onSuccess {
            _modelsState.update { list ->
                list.map {
                    if (it.languageCode == languageCode) {
                        it.copy(isDownloaded = true, isDownloading = false, errorMessage = null)
                    } else it
                }
            }
        }.onFailure { err ->
            _modelsState.update { list ->
                list.map {
                    if (it.languageCode == languageCode) {
                        it.copy(
                            isDownloading = false,
                            errorMessage = err.localizedMessage ?: "Download failed"
                        )
                    } else it
                }
            }
        }
    }

    suspend fun deleteLanguagePack(languageCode: String) {
        val mlKitLang = toMlKitLanguage(languageCode) ?: return
        runCatching {
            val model = TranslateRemoteModel.Builder(mlKitLang).build()
            modelManager.deleteDownloadedModel(model).awaitResult()
        }.onSuccess {
            _modelsState.update { list ->
                list.map {
                    if (it.languageCode == languageCode) {
                        it.copy(isDownloaded = false, isDownloading = false, errorMessage = null)
                    } else it
                }
            }
        }.onFailure { err ->
            _modelsState.update { list ->
                list.map {
                    if (it.languageCode == languageCode) {
                        it.copy(errorMessage = err.localizedMessage ?: "Delete failed")
                    } else it
                }
            }
        }
    }

    fun toMlKitLanguage(code: String): String? {
        val normalized = code.lowercase().substringBefore("-")
        return TranslateLanguage.fromLanguageTag(normalized)
    }
}
