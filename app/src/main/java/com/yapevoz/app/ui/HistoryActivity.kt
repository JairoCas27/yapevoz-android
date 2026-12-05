package com.yapevoz.app.ui

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.yapevoz.app.R
import com.yapevoz.app.data.PaymentHistoryStore
import com.yapevoz.app.data.PaymentRecord
import com.yapevoz.app.databinding.ActivityHistoryBinding
import com.yapevoz.app.databinding.ItemPaymentBinding
import com.yapevoz.app.domain.MoneyFormat
import com.yapevoz.app.domain.TimeFormat

class HistoryActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHistoryBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHistoryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnClearHistory.setOnClickListener { confirmClear() }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val records = PaymentHistoryStore.all(this)

        binding.textCount.text = getString(R.string.history_count, records.size)
        binding.historyContainer.removeAllViews()

        records.forEachIndexed { index, record ->
            if (index > 0) {
                binding.historyContainer.addView(divider())
            }
            binding.historyContainer.addView(paymentRow(record))
        }

        binding.emptyHistory.isVisible = records.isEmpty()
        binding.btnClearHistory.isEnabled = records.isNotEmpty()
    }

    private fun paymentRow(record: PaymentRecord): View {
        val row = ItemPaymentBinding.inflate(layoutInflater, binding.historyContainer, false)
        row.textName.text = record.senderName
            ?: getString(R.string.last_payment_unknown_name)
        row.textTime.text = TimeFormat.short(record.timestamp)
        row.textAmount.text = MoneyFormat.display(record.amountCents)
        return row.root
    }

    private fun divider(): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                1
            )
            setBackgroundColor(ContextCompat.getColor(this@HistoryActivity, R.color.divider))
        }
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.history_clear_confirm_title)
            .setMessage(R.string.history_clear_confirm_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.action_clear_history) { _, _ ->
                PaymentHistoryStore.clear(this)
                refresh()
                Toast.makeText(this, R.string.history_cleared, Toast.LENGTH_SHORT).show()
            }
            .show()
    }
}
