import SwiftUI

/// 破坏性操作确认：规范底部确认单，从屏幕底部升起，
/// 标题/说明在上，红色破坏按钮，取消单独在下。
/// 不用 confirmationDialog：新系统把它锚到触发按钮成气泡，
/// 锚点还会指错行（清理缓存气泡指到账号行）。
extension View {
    func destructiveConfirmation(_ title: String,
                                 message: String? = nil,
                                 confirmTitle: String,
                                 isPresented: Binding<Bool>,
                                 action: @escaping () -> Void) -> some View {
        sheet(isPresented: isPresented) {
            DestructiveConfirmationSheet(title: title, message: message,
                                         confirmTitle: confirmTitle,
                                         isPresented: isPresented,
                                         action: action)
        }
    }
}

private struct DestructiveConfirmationSheet: View {
    let title: String
    let message: String?
    let confirmTitle: String
    @Binding var isPresented: Bool
    let action: () -> Void
    // 规范底部确认单高度按内容定死：标题/说明块 + 红色按钮 + 取消。
    // 不能用 presentationSizing(.fitted)：真机上它没按内容收高，
    // 整张 sheet 撑满屏、按钮悬在中间、下面一大片空白。
    @ScaledMetric(relativeTo: .body) private var sheetHeight: CGFloat = 252

    var body: some View {
        VStack(spacing: 8) {
            VStack(spacing: 6) {
                Text(title)
                    .font(.headline)
                    .multilineTextAlignment(.center)
                if let message {
                    Text(message)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
            }
            .frame(maxWidth: .infinity)
            .padding(.horizontal, 16)
            .padding(.vertical, 16)
            .background(Color(uiColor: .secondarySystemBackground),
                        in: RoundedRectangle(cornerRadius: 16, style: .continuous))

            Button(role: .destructive) {
                action()
                isPresented = false
            } label: {
                Text(confirmTitle)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
            }
            .background(Color(uiColor: .secondarySystemBackground),
                        in: RoundedRectangle(cornerRadius: 16, style: .continuous))

            Button {
                isPresented = false
            } label: {
                Text("取消")
                    .fontWeight(.semibold)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 16)
            }
            .foregroundStyle(.primary)
            .background(Color(uiColor: .secondarySystemBackground),
                        in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        }
        .padding(.horizontal, 16)
        .padding(.top, 16)
        .padding(.bottom, 8)
        .presentationDetents([.height(sheetHeight - (message == nil ? 44 : 0))])
        .presentationDragIndicator(.hidden)
    }
}
