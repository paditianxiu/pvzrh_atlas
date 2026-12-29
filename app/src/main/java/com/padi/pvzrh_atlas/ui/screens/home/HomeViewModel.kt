package com.padi.pvzrh_atlas.ui.screens.home

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.padi.pvzrh_atlas.AppPreferences
import com.padi.pvzrh_atlas.api.AtlasApi
import com.padi.pvzrh_atlas.api.service.GeneralRetrofit
import com.padi.pvzrh_atlas.ui.theme.ThemeSettingsManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val appPreferences: AppPreferences,
    private val application: Application,
    private val themeSettingsManager: ThemeSettingsManager,
) : ViewModel() {
    data class HomeState(
        val data: HomePageData = HomePageData(),
        val isLoading: Boolean = false,
        val error: String? = null
    )

    val darkTheme = themeSettingsManager.darkTheme

    fun updateDarkTheme(value: Int) =
        viewModelScope.launch(Dispatchers.IO) {
            themeSettingsManager.setDarkTheme(value)
        }

    val appPre = appPreferences

    private val _homeState = MutableStateFlow(HomeState())
    val homeState: StateFlow<HomeState> = _homeState.asStateFlow()

    private var homeLoaded = false

    fun loadHomePage(force: Boolean = false) {
        if (_homeState.value.isLoading) return
        if (!force && homeLoaded) return

        viewModelScope.launch {
            _homeState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                val url = AtlasApi.BASE_URL + URLEncoder.encode("首页", StandardCharsets.UTF_8.toString())
                val html = GeneralRetrofit.instance.request(url).await().string()
                withContext(Dispatchers.Default) {
                    HomePageParser.parse(html)
                }.also {
                    if (it.isEmpty) throw IllegalStateException("首页数据解析失败")
                }
            }.onSuccess { data ->
                homeLoaded = true
                _homeState.value = HomeState(data = data)
            }.onFailure { e ->
                _homeState.update {
                    it.copy(isLoading = false, error = e.message ?: "加载失败")
                }
            }
        }
    }
}
