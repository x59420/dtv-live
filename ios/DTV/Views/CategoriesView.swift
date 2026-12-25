import SwiftUI

struct CategorySelection: Equatable {
    var parentId: String
    var childId: String
    var subId: String?
    var name: String
    /// 分类所属平台（分类页左上角切换平台后回传，首页跟着切）。
    var platform: Platform? = nil
    var id: String { "\(parentId)-\(childId)-\(subId ?? "")" }
}

/// 分类弹层（按预览）：顶部搜索，左一级列表，右二级网格；
/// 斗鱼点二级在右侧展开三级网格，其余直选。选中打勾，左上「全部」清除。
struct CategorySheet: View {
    /// 当前平台：规范的全平台入口在导航栏左上角，分类页里切平台会重新拉分类。
    @State private var platform: Platform
    let current: CategorySelection?
    let onSelect: (CategorySelection?, Platform) -> Void
    @Environment(\.dismiss) private var dismiss
    init(platform: Platform, current: CategorySelection?,
         onSelect: @escaping (CategorySelection?, Platform) -> Void) {
        _platform = State(initialValue: platform)
        self.current = current
        self.onSelect = onSelect
    }
    @Environment(\.horizontalSizeClass) private var sizeClass
    @Environment(\.dynamicTypeSize) private var dynamicType
    @ScaledMetric(relativeTo: .body) private var parentWidth: CGFloat = 128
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
                HStack(alignment: .top, spacing: 0) {
                    parentList
                        .frame(width: parentWidth)
                    Divider()
                    childGrid
                }
            }
            .navigationTitle("\(platform.rawValue)分类")
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $query, prompt: "搜索分类")
            .searchToolbarBehavior(.minimize)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Menu {
                        Picker("平台", selection: $platform) {
                            ForEach(Platform.allCases) { item in Text(item.rawValue).tag(item) }
                        }
                    } label: {
                        Label("切换平台", systemImage: "rectangle.stack")
                    }
                    .labelStyle(.iconOnly)
                    .accessibilityLabel("切换平台，当前\(platform.rawValue)")
                }
                ToolbarItem(placement: .topBarTrailing) { Button("取消") { dismiss() } }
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
            .onChange(of: platform) {
                categories = []
                selectedParentId = nil
                expandedChild = nil
                subs = []
                query = ""
                error = nil
                Task { await load() }
            }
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

    /// 「全部」就是 nil 选择：和一级分类共用同一个选择绑定，
    /// 标准 List 侧栏 + 系统选中态（勾/底色都由系统画），不再放一颗自绘按钮。
    private var parentSelection: Binding<String?> {
        Binding(
            get: { selectedParentId },
            set: { newValue in
                if let newValue {
                    selectedParentId = newValue
                } else {
                    selectedParentId = nil
                    onSelect(nil, platform)
                }
            })
    }

    /// 左侧一级分类：标准 List 侧栏 + 系统选择态，不再手搓选中底色和左侧竖条。
    private var parentList: some View {
        List(selection: parentSelection) {
            Text("全部")
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .leading)
                .tag(String?.none)
            ForEach(visibleParents) { category in
                // 分类名比栏目宽：允许两行完整显示，不截断成「英雄联…」。
                Text(category.name)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .tag(Optional(category.id))
            }
        }
        .listStyle(.sidebar)
        .frame(width: parentWidth)
        .onChange(of: selectedParentId) {
            expandedChild = nil
            subs = []
        }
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
                                                           subId: nil, name: expandedChild.name, platform: platform),
                                         platform)
                            }
                            ForEach(subs) { sub in
                                gridCell(name: sub.name, selected: current?.subId == sub.id) {
                                    onSelect(CategorySelection(parentId: parent.id, childId: expandedChild.id,
                                                               subId: sub.id, name: sub.name, platform: platform),
                                         platform)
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

    /// 右侧网格列数：按可用宽度自适应（手机两列、iPad 多列），
    /// 每格留够写字宽度，分类名两行完整显示，不再三列挤到截断。
    private var gridColumns: [GridItem] {
        let minWidth: CGFloat
        if dynamicType.isAccessibilitySize { minWidth = 140 }
        else if sizeClass == .regular { minWidth = dynamicType >= .xxLarge ? 120 : 96 }
        else { minWidth = dynamicType >= .xxLarge ? 110 : 84 }
        return [GridItem(.adaptive(minimum: minWidth), spacing: 10)]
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
                                           subId: nil, name: child.name, platform: platform),
                         platform)
            }
        }
    }

    /// 网格单元：选中用系统 glassProminent、其余用 glass，不再手搓底色/描边。
    private func gridCell(name: String, selected: Bool, chevron: Bool = false,
                          action: @escaping () -> Void) -> some View {
        Group {
            if selected {
                gridCellButton(name: name, selected: true, chevron: chevron, action: action)
                    .buttonStyle(.glassProminent)
            } else {
                gridCellButton(name: name, selected: false, chevron: chevron, action: action)
                    .buttonStyle(.glass)
            }
        }
        .accessibilityAddTraits(selected ? .isSelected : [])
    }

    private func gridCellButton(name: String, selected: Bool, chevron: Bool,
                                action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 3) {
                Text(name)
                    .lineLimit(2)
                    .minimumScaleFactor(0.85)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                if selected {
                    Image(systemName: "checkmark").font(.caption.weight(.bold))
                } else if chevron {
                    Image(systemName: "chevron.down").font(.caption2)
                }
            }
            .frame(maxWidth: .infinity, minHeight: 44)
            .padding(.vertical, 4)
            .contentShape(Rectangle())
        }
    }

    private func load() async {
        loading = true
        defer { loading = false }
        do {
            categories = try await PlatformService.shared.categories(platform)
            error = nil
            if let current, current.platform == nil || current.platform == platform {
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
