import SwiftUI
import UIKit

/// Commit digits, grouping, and the caret in one delegate call, including during rapid typing.
struct GroupedAmountField: UIViewRepresentable {
    let label: String
    @Binding var value: Int64

    func makeCoordinator() -> Coordinator { Coordinator(value: $value) }

    func makeUIView(context: Context) -> UITextField {
        let field = UITextField()
        field.delegate = context.coordinator
        field.keyboardType = .numberPad
        field.textAlignment = .right
        field.placeholder = "0"
        field.adjustsFontForContentSizeCategory = true
        field.font = UIFontMetrics(forTextStyle: .body).scaledFont(for: .monospacedDigitSystemFont(ofSize: 17, weight: .regular))
        field.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)

        let toolbar = UIToolbar(frame: CGRect(x: 0, y: 0, width: 0, height: 44))
        toolbar.sizeToFit()
        let done = UIBarButtonItem(
            title: "완료",
            style: .done,
            target: context.coordinator,
            action: #selector(Coordinator.dismissKeyboard)
        )
        toolbar.items = [.flexibleSpace(), done]
        field.inputAccessoryView = toolbar
        context.coordinator.field = field
        return field
    }

    func updateUIView(_ field: UITextField, context: Context) {
        context.coordinator.value = $value
        context.coordinator.field = field
        field.accessibilityLabel = label
        let text = value <= 0 ? "" : Format.grouped(value)
        if field.text != text { field.text = text }
    }

    final class Coordinator: NSObject, UITextFieldDelegate {
        var value: Binding<Int64>
        weak var field: UITextField?

        init(value: Binding<Int64>) { self.value = value }

        @objc func dismissKeyboard() {
            field?.resignFirstResponder()
        }

        func textField(_ field: UITextField, shouldChangeCharactersIn range: NSRange, replacementString replacement: String) -> Bool {
            let text = field.text ?? ""
            guard let selection = Range(range, in: text) else { return false }
            var before = text[..<selection.lowerBound].filter { $0.isASCII && $0.isNumber }
            let after = text[selection.upperBound...].filter { $0.isASCII && $0.isNumber }
            let inserted = replacement.filter { $0.isASCII && $0.isNumber }
            if !replacement.isEmpty && inserted.isEmpty { return false }
            if replacement.isEmpty && text[selection] == "," && !before.isEmpty { before.removeLast() }

            let room = max(0, 13 - before.count - after.count)
            let digits = String((before + String(inserted.prefix(room)) + after).prefix(13))
            let amount = Int64(digits) ?? 0
            let formatted = amount == 0 ? "" : Format.grouped(amount)
            field.text = formatted
            var caret = formatted.endIndex
            for _ in after {
                guard caret != formatted.startIndex else { break }
                repeat { caret = formatted.index(before: caret) }
                while caret != formatted.startIndex && formatted[caret] == ","
            }
            let offset = formatted.distance(from: formatted.startIndex, to: caret)
            if let position = field.position(from: field.beginningOfDocument, offset: offset) {
                field.selectedTextRange = field.textRange(from: position, to: position)
            }
            value.wrappedValue = amount
            return false
        }
    }
}
