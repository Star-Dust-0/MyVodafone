package io.github.stardust.myvodafone.data.remote

import io.github.stardust.myvodafone.data.Credentials

/** Where a reading comes from, so the repository can be exercised without the operator's servers. */
interface AccountSource {
    suspend fun signIn(phone: String, password: String): VodafoneApiClient.Outcome

    suspend fun refresh(credentials: Credentials): VodafoneApiClient.Outcome
}
