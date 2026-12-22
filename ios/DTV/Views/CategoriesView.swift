import SwiftUI

/// 分类弹层选中结果：一级 parentId + 二级 childId + 斗鱼三级 subId。
struct CategorySelection: Equatable {
    var parentId: String
    var childId: String
    var subId: String?
    var name: String
    var id: String { "\(parentId)-\(childId)-\(subId ?? "")" }
}

/// 分类入口：平台页右上角按钮弹出 sheet（用户定），多级在弹层内钻取：
/// 一级 Section、二级列表，斗鱼二级再钻三级（全部 + 三级），选完关弹层刷新首页。
struct CategorySheet: View {
    let platform: Platform
    let onSelect: (CategorySelection) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var categories: [LiveCategory] = []
    @State private var error: String?
    @State private var loading = false

    var body: some View {
        NavigationStack {
            List {
                ForEach(categories) { category in
                    Section(category.name) {
                        ForEach(category.children) { child in
                            if platform == .douyu {
                                NavigationLink(child.name) {
                                    DouyuSubCategoryList(parent: category, child: child, onSelect: onSelect)
                                }
                            } else {
                                Button(child.name) {
                                    onSelect(CategorySelection(parentId: category.id, childId: child.id,
                                                               subId: nil, name: child.name))
                                }
                                .foregroundStyle(.primary)
                            }
                        }
                    }
                }
            }
            .navigationTitle("\(platform.rawValue)分类")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
            }
            .overlay {
                if loading && categories.isEmpty {
                    ProgressView()
                } else if let error, categories.isEmpty {
                    ContentUnavailableView("加载失败", systemImage: "square.grid.2x2", description: Text(error))
                } else if categories.isEmpty {
                    ContentUnavailableView("暂无分类", systemImage: "square.grid.2x2")
                }
            }
            .task { await load() }
        }
        .presentationDetents([.medium, .large])
    }

    private func load() async {
        loading = true
        defer { loading = false }
        do {
            categories = try await PlatformService.shared.categories(platform)
            error = nil
        } catch {
            self.error = error.localizedDescription
        }
    }
}

/// 斗鱼三级分类：全部（二级本身）+ 三级列表。
struct DouyuSubCategoryList: View {
    let parent: LiveCategory
    let child: LiveCategory
    let onSelect: (CategorySelection) -> Void
    @State private var subs: [LiveCategory] = []
    @State private var loading = true

    var body: some View {
        List {
            Button("全部") {
                onSelect(CategorySelection(parentId: parent.id, childId: child.id,
                                           subId: nil, name: child.name))
            }
            .foregroundStyle(.primary)
            ForEach(subs) { sub in
                Button(sub.name) {
                    onSelect(CategorySelection(parentId: parent.id, childId: child.id,
                                               subId: sub.id, name: sub.name))
                }
                .foregroundStyle(.primary)
            }
        }
        .navigationTitle(child.name)
        .navigationBarTitleDisplayMode(.inline)
        .overlay { if loading { ProgressView() } }
        .task {
            subs = (try? await PlatformService.shared.douyuThreeCate(cate2Id: child.id)) ?? []
            loading = false
        }
    }
}
