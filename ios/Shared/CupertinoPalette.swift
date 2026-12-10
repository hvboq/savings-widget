import SwiftUI
import UIKit

enum CupertinoPalette {
    private static func adaptive(_ light: UInt32, _ dark: UInt32) -> Color {
        Color(uiColor: UIColor { traits in
            let rgb = traits.userInterfaceStyle == .dark ? dark : light
            return UIColor(red: CGFloat((rgb >> 16) & 255) / 255, green: CGFloat((rgb >> 8) & 255) / 255,
                           blue: CGFloat(rgb & 255) / 255, alpha: 1)
        })
    }

    static let grouped = adaptive(0xF2F2F7, 0x000000)
    static let surface = adaptive(0xFFFFFF, 0x1C1C1E)
    static let track = adaptive(0xE5E5EA, 0x2C2C2E)
    static let green = adaptive(0x248A3D, 0x30D158)
    static let greenContainer = adaptive(0xE2F6E7, 0x133A1E)
    static let onGreenContainer = adaptive(0x0A3D18, 0x9DF0B0)
    static let blue = adaptive(0x007AFF, 0x0A84FF)
    static let red = adaptive(0xFF3B30, 0xFF453A)
    static let label = adaptive(0x1C1C1E, 0xFFFFFF)
    static let secondary = adaptive(0x6C6C70, 0x98989F)
    static let separator = adaptive(0xC6C6C8, 0x38383A)
}
