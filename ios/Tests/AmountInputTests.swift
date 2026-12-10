import SwiftUI
import XCTest
@testable import SavingsWidget

@MainActor final class AmountInputTests: XCTestCase {
    func testRapidTypingKeepsEveryDigitAndCaret() {
        var amount: Int64 = 0
        let coordinator = GroupedAmountField.Coordinator(value: Binding(get: { amount }, set: { amount = $0 }))
        let field = UITextField()
        for digit in "100000" {
            let end = NSRange(location: field.text?.count ?? 0, length: 0)
            XCTAssertFalse(coordinator.textField(field, shouldChangeCharactersIn: end, replacementString: String(digit)))
        }
        XCTAssertEqual(amount, 100_000)
        XCTAssertEqual(field.text, "100,000")
        XCTAssertEqual(field.selectedTextRange.map { field.offset(from: field.beginningOfDocument, to: $0.start) }, 7)
        _ = coordinator.textField(field, shouldChangeCharactersIn: NSRange(location: 3, length: 1), replacementString: "")
        XCTAssertEqual(field.text, "10,000")
        XCTAssertEqual(amount, 10_000)
        _ = coordinator.textField(field, shouldChangeCharactersIn: NSRange(location: 1, length: 0), replacementString: "2")
        XCTAssertEqual(field.text, "120,000")
        XCTAssertEqual(field.selectedTextRange.map { field.offset(from: field.beginningOfDocument, to: $0.start) }, 2)
    }

    func testNonAsciiDigitsAreRejectedWithoutBreakingLimit() {
        var amount: Int64 = 0
        let coordinator = GroupedAmountField.Coordinator(value: Binding(get: { amount }, set: { amount = $0 }))
        let field = UITextField()
        XCTAssertFalse(coordinator.textField(field, shouldChangeCharactersIn: NSRange(location: 0, length: 0), replacementString: "١٢٣"))
        XCTAssertEqual(amount, 0)
        XCTAssertEqual(field.text ?? "", "")
        XCTAssertFalse(coordinator.textField(field, shouldChangeCharactersIn: NSRange(location: 0, length: 0), replacementString: "9"))
        XCTAssertEqual(amount, 9)
        XCTAssertEqual(field.text, "9")
        XCTAssertFalse(coordinator.textField(field, shouldChangeCharactersIn: NSRange(location: 1, length: 0), replacementString: "٤"))
        XCTAssertEqual(amount, 9)
        XCTAssertEqual(field.text, "9")
    }

    func testPasteLimitAndClear() {
        var amount: Int64 = 0
        let coordinator = GroupedAmountField.Coordinator(value: Binding(get: { amount }, set: { amount = $0 }))
        let field = UITextField()
        _ = coordinator.textField(field, shouldChangeCharactersIn: NSRange(location: 0, length: 0), replacementString: "12,345,678,901,234원")
        XCTAssertEqual(amount, 1_234_567_890_123)
        XCTAssertEqual(field.text, "1,234,567,890,123")
        _ = coordinator.textField(field, shouldChangeCharactersIn: NSRange(location: 1, length: 0), replacementString: "9")
        XCTAssertEqual(amount, 1_234_567_890_123)
        _ = coordinator.textField(field, shouldChangeCharactersIn: NSRange(location: 0, length: field.text!.count), replacementString: "")
        XCTAssertEqual(amount, 0)
        XCTAssertEqual(field.text, "")
    }
}
