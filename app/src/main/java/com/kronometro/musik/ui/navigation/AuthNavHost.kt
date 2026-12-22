package com.kronometro.musik.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.kronometro.musik.ui.MusikViewModel
import com.kronometro.musik.ui.screens.LoginScreen
import com.kronometro.musik.ui.screens.RegisterScreen

/** Navegación de acceso: login y registro, visible mientras no hay sesión iniciada. */
@Composable
fun AuthNavHost(viewModel: MusikViewModel) {
    val isLoggingIn by viewModel.isLoggingIn.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val isRegistering by viewModel.isRegistering.collectAsStateWithLifecycle()
    val registerError by viewModel.registerError.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = MusikRoutes.LOGIN
    ) {
        composable(MusikRoutes.LOGIN) {
            LoginScreen(
                isLoading = isLoggingIn,
                errorMessage = loginError,
                onLogin = viewModel::login,
                onNavigateToRegister = {
                    viewModel.clearAuthErrors()
                    navController.navigate(MusikRoutes.REGISTER)
                }
            )
        }
        composable(MusikRoutes.REGISTER) {
            RegisterScreen(
                isLoading = isRegistering,
                errorMessage = registerError,
                onRegister = viewModel::register,
                onNavigateToLogin = {
                    viewModel.clearAuthErrors()
                    navController.popBackStack()
                }
            )
        }
    }
}
