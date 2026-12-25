import SwiftUI

/// 全应用统一圆角：连续曲率（squircle），别的地方不许再写散数。
/// - card：卡片/分组容器/浮层，和系统分组卡片（16）对齐
/// - thumbnail：封面/缩略图，12
/// - icon：图标底板（如平台图标），8
enum DTVRadius {
    static let card: CGFloat = 16
    static let thumbnail: CGFloat = 12
    static let icon: CGFloat = 8

    static func rect(_ radius: CGFloat) -> RoundedRectangle {
        RoundedRectangle(cornerRadius: radius, style: .continuous)
    }
}

extension View {
    /// 系统分组卡片底色 + 统一连续圆角。
    func dtvCardSurface() -> some View {
        background(Color(.secondarySystemGroupedBackground),
                   in: RoundedRectangle(cornerRadius: DTVRadius.card, style: .continuous))
    }
}
