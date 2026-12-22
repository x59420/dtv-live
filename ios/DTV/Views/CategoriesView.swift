import SwiftUI

struct CategorySelection: Equatable {
    var parentId: String
    var childId: String
    var subId: String?
    var name: String
    var id: String { "\(parentId)-\(childId)-\(subId ?? "")" }
}

/// 分类弹层：可搜索、选中打勾、顶部全部清除；斗鱼钻三级，其余直选，行尾标记区分。
struct CategorySheet: View {
    let platform: Platform
    let current: CategorySelection?
    let onSelect: (CategorySelection?) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var categories: [LiveCategory] = []
    @State private var error: String?
    @State private var loading = false
    @State private var query = ""

    private var filtered: [LiveCategory] {
        guard !query.isEmpty else { return categories }
        return categories.compactMap { category in
            let children = category.children.filter { $0.name.localizedStandardContains(query) }
            return children.isEmpty ? nil : LiveCategory(id: category.id, name: category.name, children: children)
        }
    }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Button { onSelect(nil) } label: {
                        HStack {
                            Text("全部").foregroundStyle(.primary)
                            Spacer()
                            if current == nil { Image(systemName: "checkmark").foregroundStyle(.tint) }
                        }
                    }
                }
                ForEach(filtered) { category in
                    Section(category.name) {
                        ForEach(category.children) { child in
                            if platform == .douyu {
                                NavigationLink {
                                    DouyuSubCategoryList(parent: category, child: child,
                                                         current: current, onSelect: onSelect)
                                } label: {
                                    HStack {
                                        Text(child.name)
                                        Spacer()
                                        if current?.childId == child.id {
                                            Image(systemName: "checkmark").foregroundStyle(.tint)
                                        }
                                    }
                                }
                            } else {
                                Button {
                                    onSelect(CategorySelection(parentId: category.id, childId: child.id,
                                                               subId: nil, name: child.name))
                                } label: {
                                    HStack {
                                        Text(child.name).foregroundStyle(.primary)
                                        Spacer()
                                        if current?.childId == child.id && current?.parentId == category.id {
                                            Image(systemName: "checkmark").foregroundStyle(.tint)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .searchable(text: $query, prompt: "搜索分类")
            .navigationTitle("\(platform.rawValue)分类")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消") { dismiss() } }
            }
            .overlay {
                if loading && categories.isEmpty {
                    ProgressView()
                } else if error != nil, categories.isEmpty {
                    ContentUnavailableView {
                        Label("加载失败", systemImage: "square.grid.2x2")
                    } description: {
                        Text("暂时拿不到分类，检查网络后重试。")
                    } actions: {
                        Button("重试") { Task { await load() } }.buttonStyle(.glassProminent)
                    }
                } else if categories.isEmpty && !loading {
                    ContentUnavailableView("暂无分类", systemImage: "square.grid.2x2")
                } else if filtered.isEmpty {
                    ContentUnavailableView.search(text: query)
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

struct DouyuSubCategoryList: View {
    let parent: LiveCategory
    let child: LiveCategory
    let current: CategorySelection?
    let onSelect: (CategorySelection?) -> Void
    @State private var subs: [LiveCategory] = []
    @State private var loading = true
    @State private var query = ""

    var body: some View {
        List {
            Button { onSelect(CategorySelection(parentId: parent.id, childId: child.id, subId: nil, name: child.name)) } label: {
                HStack {
                    Text("全部").foregroundStyle(.primary)
                    Spacer()
                    if current?.childId == child.id && current?.subId == nil {
                        Image(systemName: "checkmark").foregroundStyle(.tint)
                    }
                }
            }
            ForEach(subs.filter { query.isEmpty || $0.name.localizedStandardContains(query) }) { sub in
                Button {
                    onSelect(CategorySelection(parentId: parent.id, childId: child.id, subId: sub.id, name: sub.name))
                } label: {
                    HStack {
                        Text(sub.name).foregroundStyle(.primary)
                        Spacer()
                        if current?.subId == sub.id { Image(systemName: "checkmark").foregroundStyle(.tint) }
                    }
                }
            }
        }
        .searchable(text: $query, prompt: "搜索分类")
        .navigationTitle(child.name)
        .navigationBarTitleDisplayMode(.inline)
        .overlay { if loading { ProgressView() } }
        .task {
            subs = (try? await PlatformService.shared.douyuThreeCate(cate2Id: child.id)) ?? []
            loading = false
        }
    }
}
