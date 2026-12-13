package com.example.glimpse.auth

import androidx.lifecycle.ViewModel

class AuthViewModel : ViewModel(){

    private val repository= AuthRepository()

    fun signUp(
        name: String,
        email:String,
        password:String,
        onSuccess:()->Unit,
        onFailure:(Exception)->Unit
    ){
        repository.signUp(
            name,
            email,
            password,
            onSuccess,
            onFailure
        )
    }
    fun login(
        email: String,
        password: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        repository.login(
            email,
            password,
            onSuccess,
            onFailure
        )
    }

    fun sendPasswordReset(email: String, onSuccess: () -> Unit, onFailure: (Exception) -> Unit) =
        repository.sendPasswordReset(email, onSuccess, onFailure)

    fun isEmailVerified() = repository.isEmailVerified()

    fun refreshEmailVerified(onResult: (Boolean) -> Unit) = repository.refreshEmailVerified(onResult)

    fun resendVerificationEmail(onSuccess: () -> Unit, onFailure: (Exception) -> Unit) =
        repository.resendVerificationEmail(onSuccess, onFailure)

    fun signOut(onDone: () -> Unit) = repository.signOut(onDone)

    fun deleteAccount(password: String, onSuccess: () -> Unit, onFailure: (Exception) -> Unit) =
        repository.deleteAccount(password, onSuccess, onFailure)
}
