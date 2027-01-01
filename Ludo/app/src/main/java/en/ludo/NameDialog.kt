package en.ludo

import android.app.AlertDialog
import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import en.ludo.ui.PlayerName

/** Asks for the name of a player with the keyboard of the TV. [onDone] is not called after Back. */
fun showNameDialog(context: Context, title: String, name: String, onDone: (String) -> Unit) {
    val input = EditText(context).apply {
        setText(name)
        hint = title
        setSingleLine()
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS
        imeOptions = EditorInfo.IME_ACTION_DONE
        filters = arrayOf(InputFilter.LengthFilter(PlayerName.MAX_LENGTH))
        selectAll()
    }
    val padding = (24 * context.resources.displayMetrics.density).toInt()
    val frame = FrameLayout(context).apply {
        setPadding(padding, padding / 2, padding, 0)
        addView(input)
    }
    val dialog = AlertDialog.Builder(context)
        .setTitle(context.getString(R.string.name_title, title))
        .setView(frame)
        .setPositiveButton(R.string.name_done) { _, _ -> onDone(input.text.toString()) }
        .create()
    input.setOnEditorActionListener { _, _, _ ->
        onDone(input.text.toString())
        dialog.dismiss()
        true
    }
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
    dialog.show()
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).textSize = 20f // Readable from the couch.
    input.requestFocus()
}
