import SwiftUI

struct CategorySelection: Equatable {
    var parentId: String
    var childId: String
    var subId: String?
    var name: String
    var id: String { "\(parentId)-\(childId)-\(subId ?? "")" }
}

/// 分类弹层（按预览）：顶部搜索，左一级列表，右二级网格；
/// 斗鱼点二级在右侧展开三级网格，其余直选。选中打勾，左上「全部」清除。
struct CategorySheet: View {
    let platform: Platform
    let current: CategorySelection?
    let onSelect: (CategorySelection?) -> Void
    @Environment(\.dismiss) private var dismiss
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(\.dynamicTypeSize) private var dynamicType
    @ScaledMetric(relativeTo: .subheadline) private var parentWidth: CGFloat = 104
    @State private var categories: [LiveCategory] = []
    @State private var error: String?
    @State private var loading = false
    @State private var query = ""
    @State private var selectedParentId: String?
    @State private var expandedChild: LiveCategory?
    @State private var subs: [LiveCategory] = []
    @State private var loadingSubs = false

    private var visibleParents: [LiveCategory] {
        guard !query.isEmpty else { return categories }
        return categories.filter { category in
            category.name.localizedStandardContains(query)
                || category.children.contains { $0.name.localizedStandardContains(query) }
        }
    }

    private var selectedParent: LiveCategory? {
        visibleParents.first { $0.id == selectedParentId } ?? visibleParents.first
    }

    private var visibleChildren: [LiveCategory] {
        guard let parent = selectedParent else { return [] }
        guard !query.isEmpty else { return parent.children }
        let matched = parent.children.filter { $0.name.localizedStandardContains(query) }
        return matched.isEmpty ? parent.children : matched
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                searchField
                Divider()
                HStack(alignment: .top, spacing: 0) {
                    parentList
                        .frame(width: parentWidth)
                    Divider()
                    childGrid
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
                } else if visibleParents.isEmpty {
                    ContentUnavailableView.search(text: query)
                }
            }
            .task { await load() }
            .onChange(of: query) {
                // 搜索后左栏自动定位到第一个命中的一级，右侧直接看命中二级。
                expandedChild = nil
                subs = []
                if !visibleParents.contains(where: { $0.id == selectedParentId }) {
                    selectedParentId = visibleParents.first?.id
                }
            }
        }
        .presentationDetents([.large])
    }

    private var searchField: some View {
        HStack(spacing: 6) {
            Image(systemName: "magnifyingglass").foregroundStyle(.secondary)
            TextField("搜索分类", text: $query)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
            if !query.isEmpty {
                Button("清除", systemImage: "xmark.circle.fill") { query = "" }
                    .labelStyle(.iconOnly)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(.horizontal, 12).padding(.vertical, 8)
        .background(.quaternary, in: RoundedRectangle(cornerRadius: 10))
        .padding(.horizontal, 16).padding(.vertical, 10)
    }

    private var parentList: some View {
        ScrollView {
            LazyVStack(spacing: 0) {
                parentRow(id: nil, name: "全部", selected: current == nil && expandedChild == nil) {
                    onSelect(nil)
                }
                ForEach(visibleParents) { category in
                    parentRow(id: category.id, name: category.name,
                              selected: selectedParent?.id == category.id) {
                        selectedParentId = category.id
                        expandedChild = nil
                        subs = []
                    }
                }
            }
        }
        .background(Color(.secondarySystemBackground))
    }

    private func parentRow(id: String?, name: String, selected: Bool,
                           action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 4) {
                Text(name)
                    .font(selected ? .subheadline.weight(.semibold) : .subheadline)
                    .foregroundStyle(selected ? Color.accentColor : .primary)
                    .lineLimit(1)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 12).padding(.vertical, 13)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(selected ? Color(.systemBackground) : .clear)
            .overlay(alignment: .leading) {
                if selected {
                    Rectangle().fill(Color.accentColor).frame(width: 3)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private var childGrid: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                if let parent = selectedParent {
                    Text(parent.name).font(.headline)
                    if visibleChildren.isEmpty {
                        Text("这个一级分类下暂无二级分类。")
                            .font(.footnote).foregroundStyle(.secondary)
                    }
                    LazyVGrid(columns: gridColumns, spacing: 10) {
                        ForEach(visibleChildren) { child in
                            childCell(parent: parent, child: child)
                        }
                    }
                    if platform == .douyu, let expandedChild {
                        Divider()
                        HStack {
                            Text("\(expandedChild.name) · 三级分类").font(.headline)
                            Spacer()
                            if loadingSubs { ProgressView() }
                        }
                        LazyVGrid(columns: gridColumns, spacing: 10) {
                            gridCell(name: "全部",
                                     selected: current?.childId == expandedChild.id && current?.subId == nil) {
                                onSelect(CategorySelection(parentId: parent.id, childId: expandedChild.id,
                                                           subId: nil, name: expandedChild.name))
                            }
                            ForEach(subs) { sub in
                                gridCell(name: sub.name, selected: current?.subId == sub.id) {
                                    onSelect(CategorySelection(parentId: parent.id, childId: expandedChild.id,
                                                               subId: sub.id, name: sub.name))
                                }
                            }
                        }
                        if !loadingSubs && subs.isEmpty {
                            Text("暂无三级分类，点「全部」看这个二级分类。")
                                .font(.footnote).foregroundStyle(.secondary)
                        }
                    }
                }
            }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    /// 右侧网格列数：iPad 多列、大字体少列，手机默认三列。
    private var gridColumns: [GridItem] {
        let count: Int
        if dynamicType.isAccessibilitySize { count = 2 }
        else if sizeClass == .regular { count = dynamicType >= .xxLarge ? 4 : 5 }
        else { count = dynamicType >= .xxLarge ? 2 : 3 }
        return Array(repeating: GridItem(.flexible(), spacing: 10), count: count)
    }

    private func childCell(parent: LiveCategory, child: LiveCategory) -> some View {
        let isCurrent = current?.childId == child.id && current?.parentId == parent.id
        let isExpanded = expandedChild?.id == child.id
        return gridCell(name: child.name, selected: isCurrent || isExpanded,
                        chevron: platform == .douyu) {
            if platform == .douyu {
                expandedChild = child
                Task { await loadSubs(child: child) }
            } else {
                onSelect(CategorySelection(parentId: parent.id, childId: child.id,
                                           subId: nil, name: child.name))
            }
        }
    }

    private func gridCell(name: String, selected: Bool, chevron: Bool = false,
                          action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 2) {
                Text(name)
                    .font(.subheadline)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                if selected {
                    Image(systemName: "checkmark").font(.caption.weight(.bold))
                } else if chevron {
                    Image(systemName: "chevron.down").font(.caption2)
                }
            }
            .foregroundStyle(selected ? Color.accentColor : .primary)
            .frame(maxWidth: .infinity, minHeight: 40)
            .padding(.horizontal, 4)
            .background(selected ? Color.accentColor.opacity(0.12) : Color(.secondarySystemBackground),
                        in: RoundedRectangle(cornerRadius: 10))
            .overlay {
                if selected {
                    RoundedRectangle(cornerRadius: 10)
                        .stroke(Color.accentColor, lineWidth: 1)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private func load() async {
        loading = true
        defer { loading = false }
        do {
            categories = try await PlatformService.shared.categories(platform)
            error = nil
            if let current {
                selectedParentId = current.parentId
            } else {
                selectedParentId = categories.first?.id
            }
        } catch {
            self.error = error.localizedDescription
        }
    }

    private func loadSubs(child: LiveCategory) async {
        loadingSubs = true
        subs = []
        let result = (try? await PlatformService.shared.douyuThreeCate(cate2Id: child.id)) ?? []
        // 快速连点多个二级时，旧请求结果不许盖掉当前展开的那个。
        guard expandedChild?.id == child.id else { return }
        subs = result
        loadingSubs = false
    }
}
