package com.directorx.editor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.directorx.editor.engine.billing.PlayBillingRepository
import com.directorx.editor.engine.billing.MembershipState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MembershipViewModel @Inject constructor(
    private val billing: PlayBillingRepository,
) : ViewModel() {
    val state: StateFlow<MembershipState> = billing.membershipState

    init {
        viewModelScope.launch { billing.refresh() }
    }

    fun refresh() = viewModelScope.launch { billing.refresh() }
    fun restore() = viewModelScope.launch { billing.restore() }
    fun redeem(code: String, onSuccess: () -> Unit = {}) = viewModelScope.launch {
        if (billing.redeemCode(code)) onSuccess()
    }
    fun purchase(activity: android.app.Activity, productId: String, basePlanId: String) =
        viewModelScope.launch { billing.purchase(activity, productId, basePlanId) }
    fun purchaseWatermarkFreeSubscription(activity: android.app.Activity) =
        viewModelScope.launch { billing.purchaseWatermarkFreeSubscription(activity) }
    fun generate(tier: String, days: Int, count: Int) =
        viewModelScope.launch { billing.generateCodes(tier, days, count) }
    fun revoke(code: String, onSuccess: () -> Unit = {}) = viewModelScope.launch {
        if (billing.revokeCode(code)) onSuccess()
    }
    fun deleteAccount(onSuccess: () -> Unit = {}) = viewModelScope.launch {
        if (billing.deleteAccount()) onSuccess()
    }
}
