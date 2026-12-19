import SwiftUI
import UIKit

/// 社交：公屏 / 私聊 / 队伍频道 / 队伍设置。
struct ChatView: View {
    @EnvironmentObject var store: AppState
    @State private var tab = 0
    @State private var draft = ""
    @State private var showTransfer = false
    @State private var showOnline = false

    var body: some View {
        VStack(spacing: 8) {
            Picker("", selection: tabBinding) {
                Text("公屏").tag(0)
                Text("私聊").tag(1)
                Text("队伍频道").tag(2)
                Text("队伍").tag(3)
            }
            .pickerStyle(SegmentedPickerStyle())
            .labelsHidden()
            .padding(.horizontal, 16)
            .padding(.top, 6)

            if tab == 3 {
                TeamView()
            } else if tab == 1 {
                PrivateChatView()
            } else {
                onlineBar
                messageList
                if store.muted {
                    mutedBar
                } else {
                    inputBar
                }
            }
        }
        .sheet(isPresented: $showTransfer) {
            TransferSheet().environmentObject(self.store)
        }
        .sheet(isPresented: $showOnline) {
            OnlineSheet().environmentObject(self.store)
        }
        .onAppear {
            switch tab {
            case 1: store.channel = "private"
            case 2: store.channel = "team"
            case 3: break
            default: store.channel = "world"
            }
            store.loadTeam()
            Task {
                await store.loadOnline()
                await store.loadChat()
            }
        }
    }

    private var tabBinding: Binding<Int> {
        Binding(get: { tab }, set: { v in
            tab = v
            switch v {
            case 0: store.channel = "world"
            case 1: store.channel = "private"
            case 2: store.channel = "team"
            default:
                // 队伍页：每次进来都刷新一下队伍数据（申请、成员、开关状态）
                store.loadTeam()
                return
            }
            Task { await store.loadChat() }
        })
    }

    // MARK: 消息

    /// 社交页顶部：在线玩家（点开话题时也能看到谁在）
    private var onlineBar: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Text("在线玩家").font(.system(size: 12, weight: .semibold))
                    .foregroundColor(DS.muted)
                Text("\(store.online.count) 人").font(.system(size: 12, weight: .bold))
                    .foregroundColor(store.accent.color)
                Spacer()
                Button(action: { showOnline = true }) {
                    HStack(spacing: 2) {
                        Text("全部").font(.system(size: 12, weight: .semibold))
                        Image(systemName: "chevron.right").font(.system(size: 10, weight: .bold))
                    }
                    .foregroundColor(store.accent.color)
                }
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    if store.online.isEmpty {
                        Text("现在没有玩家在线").font(.system(size: 12))
                            .foregroundColor(DS.muted)
                    }
                    ForEach(store.online) { p in
                        Text(p.id)
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(DS.text)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 4)
                            .background(DS.chip)
                            .cornerRadius(10)
                    }
                }
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 2)
    }

    private var messageList: some View {
        ScrollView(.vertical, showsIndicators: false) {
            VStack(spacing: 10) {
                ForEach(Array(store.messages.reversed()), id: \.id) { m in
                    row(m)
                        .rotationEffect(.radians(.pi))
                        .scaleEffect(x: -1, y: 1, anchor: .center)
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .rotationEffect(.radians(.pi))
        .scaleEffect(x: -1, y: 1, anchor: .center)
        .background(DS.bg)
        .onTapGesture { hideKeyboard() }
    }

    @ViewBuilder
    private func row(_ m: ChatMessage) -> some View {
        if m.name.isEmpty {
            // 上下线之类的系统提示：居中灰胶囊，后面带时间
            HStack(spacing: 6) {
                Text(m.text).font(.system(size: 12))
                Text(hm(m.time)).font(.system(size: 11)).foregroundColor(DS.muted)
            }
            .foregroundColor(DS.muted)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(DS.chip)
            .cornerRadius(10)
            .frame(maxWidth: .infinity, alignment: .center)
        } else if mine(m) {
            // 自己发的：靠右、主题色气泡
            VStack(alignment: .trailing, spacing: 4) {
                Text("我 · \(hm(m.time))\(tag(m.source))")
                    .font(.system(size: 11))
                    .foregroundColor(DS.muted)
                Text(m.text)
                    .font(.system(size: 14))
                    .foregroundColor(.white)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(store.accent.color)
                    .cornerRadius(12)
            }
            .frame(maxWidth: .infinity, alignment: .trailing)
        } else {
            VStack(alignment: .leading, spacing: 4) {
                Text("\(m.name) · \(hm(m.time))\(tag(m.source))")
                    .font(.system(size: 11))
                    .foregroundColor(DS.muted)
                Text(m.text)
                    .font(.system(size: 14))
                    .foregroundColor(DS.text)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(DS.card)
                    .cornerRadius(12)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func mine(_ m: ChatMessage) -> Bool {
        !store.name.isEmpty &&
            m.name.compare(store.name, options: .caseInsensitive) == .orderedSame
    }

    private func tag(_ source: String) -> String {
        switch source {
        case "app": return " · App"
        case "link": return " · FS1安卓端"
        case "SizhiAI": return " · SizhiAI"
        case "console": return " · 控制台"
        default: return " · 游戏"
        }
    }

    private func hm(_ d: Date) -> String {
        let f = DateFormatter()
        f.dateFormat = "HH:mm"
        return f.string(from: d)
    }

    // MARK: 输入条

    private var inputBar: some View {
        HStack(spacing: 8) {
            ChatInputField(text: $draft, placeholder: "说点什么…", onSend: send)
                .frame(height: 36)

            Button(action: hideKeyboard) {
                Image(systemName: "keyboard.chevron.compact.down")
                    .font(.system(size: 16, weight: .semibold))
                    .frame(width: 34, height: 34)
            }
            .background(DS.chip)
            .foregroundColor(DS.text)
            .cornerRadius(9)

            Button(action: send) {
                Text("发送")
                    .font(.system(size: 14, weight: .semibold))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
            }
            .background(store.accent.color)
            .foregroundColor(.white)
            .cornerRadius(9)
            .disabled(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

            Button(action: { showTransfer = true }) {
                Text("转账")
                    .font(.system(size: 14, weight: .semibold))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
            }
            .background(DS.chip)
            .foregroundColor(DS.text)
            .cornerRadius(9)
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 8)
    }

    private var mutedBar: some View {
        HStack(spacing: 8) {
            Image(systemName: "speaker.slash.fill")
                .font(.system(size: 13))
                .foregroundColor(DS.muted)
            Text(store.muteText)
                .font(.system(size: 13))
                .foregroundColor(DS.muted)
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .background(DS.chip)
        .cornerRadius(10)
        .padding(.horizontal, 16)
        .padding(.bottom, 8)
    }

    private func hideKeyboard() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder),
                                        to: nil, from: nil, for: nil)
    }

    private func send() {
        if store.muted { store.toast(store.muteText); return }
        let t = draft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        draft = ""
        store.send(t)
    }
}

/// 私聊：好友条 + 当前好友的独立历史 + 底部固定输入条。
/// 所有状态在 AppState 中独立保存，定时轮询只更新有变化的部分，不重建输入框。
struct PrivateChatView: View {
    @EnvironmentObject var store: AppState

    private var hasFriend: Bool { !store.privateFriend.isEmpty }
    private var canType: Bool {
        hasFriend && store.privateAvailable && store.privateFriendOnline && !store.muted
    }
    private var draftValid: Bool {
        let t = store.privateDraft.trimmingCharacters(in: .whitespacesAndNewlines)
        return !t.isEmpty && store.privateDraft.utf16.count <= 300
    }
    private var canSend: Bool { canType && !store.privateSending && draftValid }

    var body: some View {
        VStack(spacing: 8) {
            friendBar
            peerBar
            messageArea
            noticeBar
            composer
        }
    }

    // MARK: 好友选择

    private var friendSummary: String {
        if !store.privateLoaded { return "读取中…" }
        if !store.privateAvailable { return "不可用" }
        let online = store.privateFriends.filter { $0.online }.count
        return "\(online) 在线 / \(store.privateFriends.count) 位"
    }

    private var friendBar: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                Text("好友私聊")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(DS.text2)
                Spacer(minLength: 4)
                Text(friendSummary)
                    .font(.system(size: 12))
                    .foregroundColor(DS.muted)
            }
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 6) {
                    friendBarContent
                }
                .padding(.vertical, 1)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(DS.card)
        .cornerRadius(14)
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(DS.cardLine, lineWidth: 1)
        )
        .padding(.horizontal, 16)
    }

    @ViewBuilder
    private var friendBarContent: some View {
        if !store.privateLoaded {
            Text("正在读取好友…")
                .font(.system(size: 12))
                .foregroundColor(DS.muted)
        } else if !store.privateFriendsError.isEmpty && store.privateFriends.isEmpty {
            Text("好友加载失败：" + store.privateFriendsError)
                .font(.system(size: 12))
                .foregroundColor(.red)
                .fixedSize(horizontal: false, vertical: true)
            retryButton("重试", color: .red)
        } else if !store.privateAvailable {
            Text("服务器暂未启用好友功能")
                .font(.system(size: 12))
                .foregroundColor(DS.muted)
        } else if store.privateFriends.isEmpty {
            Text("还没有好友，在游戏里添加好友后会显示在这里")
                .font(.system(size: 12))
                .foregroundColor(DS.muted)
        } else {
            ForEach(store.privateFriends) { f in
                friendChip(f)
            }
            if !store.privateFriendsError.isEmpty {
                retryButton("刷新失败，重试", color: .red)
            }
        }
    }

    private func retryButton(_ title: String, color: Color) -> some View {
        Button(action: {
            Task { await store.loadPrivateFriends() }
        }) {
            Text(title)
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(color)
                .padding(.horizontal, 8)
                .padding(.vertical, 5)
        }
        .buttonStyle(PlainButtonStyle())
    }

    private func friendChip(_ f: PrivateFriend) -> some View {
        let selected = f.name == store.privateFriend
        return Button(action: {
            store.selectPrivateFriend(f.name)
        }) {
            HStack(spacing: 5) {
                Circle()
                    .fill(f.online ? DS.green : DS.muted)
                    .frame(width: 7, height: 7)
                Text(f.name)
                    .font(.system(size: 13, weight: selected ? .semibold : .medium))
                    .foregroundColor(selected ? store.accent.color : DS.text)
                    .lineLimit(1)
            }
            .padding(.horizontal, 10)
            .padding(.vertical, 6)
            .background(selected ? store.accent.soft : DS.chip)
            .cornerRadius(12)
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(selected ? store.accent.color : Color.clear, lineWidth: 1)
            )
        }
        .buttonStyle(PlainButtonStyle())
        .accessibility(label: Text("\(f.name)，\(f.online ? "在线" : "离线")"))
    }

    // MARK: 当前会话

    private var peerBar: some View {
        HStack(spacing: 8) {
            Text(hasFriend ? store.privateFriend : "私聊")
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(DS.text)
                .lineLimit(1)
            Spacer(minLength: 4)
            if hasFriend {
                Text(store.privateFriendOnline ? "● 在线" : "离线")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(store.privateFriendOnline ? DS.green : DS.muted)
            }
        }
        .padding(.horizontal, 16)
        .padding(.top, 2)
    }

    private var emptyText: String {
        if !hasFriend {
            if !store.privateLoaded { return "正在读取好友…" }
            if !store.privateFriendsError.isEmpty && store.privateFriends.isEmpty {
                return "好友列表读取失败，请点击上方重试"
            }
            if !store.privateAvailable { return "服务器暂未启用好友功能" }
            if store.privateFriends.isEmpty { return "还没有好友，可在游戏内添加好友后再来私聊" }
            return "选择上方好友，查看历史消息或开始私聊"
        }
        if !store.privateThreadLoaded { return "正在读取聊天记录…" }
        if !store.privateError.isEmpty { return store.privateError }
        return "还没有聊天记录，发条消息打个招呼吧"
    }

    private var emptyIsError: Bool {
        hasFriend && store.privateThreadLoaded && !store.privateError.isEmpty
    }

    @ViewBuilder
    private var messageArea: some View {
        if store.privateMessages.isEmpty {
            VStack(spacing: 0) {
                Text(emptyText)
                    .font(.system(size: 12.5))
                    .foregroundColor(emptyIsError ? .red : DS.muted)
                    .multilineTextAlignment(.center)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.horizontal, 24)
                    .padding(.top, 28)
                Spacer(minLength: 0)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        } else {
            ScrollView(.vertical, showsIndicators: false) {
                VStack(spacing: 10) {
                    ForEach(Array(store.privateMessages.reversed()), id: \.id) { m in
                        row(m)
                            .rotationEffect(.radians(.pi))
                            .scaleEffect(x: -1, y: 1, anchor: .center)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .rotationEffect(.radians(.pi))
            .scaleEffect(x: -1, y: 1, anchor: .center)
            .background(DS.bg)
            .onTapGesture { hideKeyboard() }
        }
    }

    @ViewBuilder
    private func row(_ m: ChatMessage) -> some View {
        if m.name.isEmpty {
            HStack(spacing: 6) {
                Text(m.text).font(.system(size: 12))
                Text(hm(m.time)).font(.system(size: 11)).foregroundColor(DS.muted)
            }
            .foregroundColor(DS.muted)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(DS.chip)
            .cornerRadius(10)
            .frame(maxWidth: .infinity, alignment: .center)
        } else if mine(m) {
            VStack(alignment: .trailing, spacing: 4) {
                Text("我 · \(hm(m.time))\(tag(m.source))")
                    .font(.system(size: 11))
                    .foregroundColor(DS.muted)
                    .multilineTextAlignment(.trailing)
                Text(m.text)
                    .font(.system(size: 14))
                    .foregroundColor(.white)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(store.accent.color)
                    .cornerRadius(12)
            }
            .frame(maxWidth: .infinity, alignment: .trailing)
        } else {
            VStack(alignment: .leading, spacing: 4) {
                Text("\(m.name) · \(hm(m.time))\(tag(m.source))")
                    .font(.system(size: 11))
                    .foregroundColor(DS.muted)
                    .multilineTextAlignment(.leading)
                Text(m.text)
                    .font(.system(size: 14))
                    .foregroundColor(DS.text)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 9)
                    .background(DS.card)
                    .cornerRadius(12)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func mine(_ m: ChatMessage) -> Bool {
        !store.name.isEmpty &&
            m.name.compare(store.name, options: .caseInsensitive) == .orderedSame
    }

    private func tag(_ source: String) -> String {
        switch source {
        case "app": return " · App"
        case "game": return " · 游戏"
        case "link": return " · FS1安卓端"
        case "SizhiAI": return " · SizhiAI"
        case "console": return " · 控制台"
        default: return " · 游戏"
        }
    }

    private func hm(_ d: Date) -> String {
        let f = DateFormatter()
        f.dateFormat = "HH:mm"
        return f.string(from: d)
    }

    // MARK: 状态提示与输入

    private var noticeText: String {
        if !hasFriend {
            if !store.privateLoaded { return "正在读取好友…" }
            if !store.privateFriendsError.isEmpty && store.privateFriends.isEmpty {
                return "好友列表读取失败，请点击上方重试"
            }
            if !store.privateAvailable { return "服务器暂未启用好友功能" }
            return "选择好友后即可查看历史记录并发送私聊"
        }
        if !store.privateError.isEmpty { return store.privateError }
        if !store.privateSendError.isEmpty { return store.privateSendError }
        if !store.privateAvailable { return "服务器暂未启用好友功能" }
        if store.muted { return "你已被禁言，暂时不能发送私聊消息" }
        if !store.privateFriendOnline {
            return store.privateThreadLoaded ? "对方已离线，仅可查看历史消息" : "正在确认好友在线状态…"
        }
        return "仅对方可见 · 最多 300 字"
    }

    private var noticeColor: Color {
        if hasFriend && (!store.privateError.isEmpty || !store.privateSendError.isEmpty) {
            return .red
        }
        return DS.muted
    }

    private var noticeBar: some View {
        HStack(spacing: 8) {
            Text(noticeText)
                .font(.system(size: 12))
                .foregroundColor(noticeColor)
                .fixedSize(horizontal: false, vertical: true)
            Spacer(minLength: 4)
            if hasFriend {
                Text("\(store.privateDraft.utf16.count)/300")
                    .font(.system(size: 11))
                    .foregroundColor(DS.muted)
            }
        }
        .padding(.horizontal, 16)
    }

    private var privatePlaceholder: String {
        if canType { return "说点什么…" }
        if !hasFriend {
            return (store.privateLoaded && !store.privateAvailable) ? "好友功能暂不可用" : "请先选择好友"
        }
        if !store.privateAvailable { return "好友功能暂不可用" }
        if store.muted { return "你已被禁言" }
        return "对方已离线，仅可查看历史消息"
    }

    private var composer: some View {
        HStack(spacing: 8) {
            ChatInputField(text: $store.privateDraft, placeholder: privatePlaceholder,
                           maxLength: 300, enabled: canType, onSend: sendPrivate)
                .frame(height: 36)
                .opacity(canType ? 1 : 0.65)

            Button(action: hideKeyboard) {
                Image(systemName: "keyboard.chevron.compact.down")
                    .font(.system(size: 16, weight: .semibold))
                    .frame(width: 34, height: 34)
            }
            .background(DS.chip)
            .foregroundColor(DS.text)
            .cornerRadius(9)

            Button(action: sendPrivate) {
                Text(store.privateSending ? "发送中" : "发送")
                    .font(.system(size: 14, weight: .semibold))
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
            }
            .background(canSend ? store.accent.color : DS.chip)
            .foregroundColor(canSend ? .white : DS.muted)
            .cornerRadius(9)
            .disabled(!canSend)
        }
        .padding(.horizontal, 16)
        .padding(.bottom, 8)
    }

    private func hideKeyboard() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder),
                                        to: nil, from: nil, for: nil)
    }

    private func sendPrivate() {
        guard canSend else { return }
        store.sendPrivate(store.privateDraft)
    }
}

/// 原生输入框：回车键就是「发送」，并且发送后能可靠清空（中文输入法也不会把拼音留下）。
struct ChatInputField: UIViewRepresentable {
    @Binding var text: String
    var placeholder: String
    var maxLength: Int
    var enabled: Bool
    var onSend: () -> Void

    init(text: Binding<String>, placeholder: String, maxLength: Int = 0, enabled: Bool = true, onSend: @escaping () -> Void) {
        self._text = text
        self.placeholder = placeholder
        self.maxLength = maxLength
        self.enabled = enabled
        self.onSend = onSend
    }

    func makeUIView(context: Context) -> UITextField {
        let f = UITextField()
        f.placeholder = placeholder
        f.isEnabled = enabled
        f.textColor = enabled ? UIColor.label : UIColor.secondaryLabel
        f.borderStyle = .roundedRect
        f.returnKeyType = enabled ? .send : .done
        f.autocorrectionType = .no
        f.autocapitalizationType = .none
        f.font = UIFont.systemFont(ofSize: 15)
        f.delegate = context.coordinator
        f.addTarget(context.coordinator, action: #selector(Coordinator.changed(_:)), for: .editingChanged)
        f.setContentHuggingPriority(.defaultLow, for: .horizontal)
        f.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        return f
    }

    func updateUIView(_ ui: UITextField, context: Context) {
        context.coordinator.parent = self
        if ui.placeholder != placeholder { ui.placeholder = placeholder }
        if ui.isEnabled != enabled { ui.isEnabled = enabled }
        let color: UIColor = enabled ? .label : .secondaryLabel
        if ui.textColor != color { ui.textColor = color }
        let keyType: UIReturnKeyType = enabled ? .send : .done
        if ui.returnKeyType != keyType { ui.returnKeyType = keyType }
        if ui.text != text { ui.text = text }
    }

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    final class Coordinator: NSObject, UITextFieldDelegate {
        var parent: ChatInputField
        init(_ p: ChatInputField) { parent = p }

        @objc func changed(_ f: UITextField) {
            parent.text = f.text ?? ""
        }

        func textField(_ textField: UITextField, shouldChangeCharactersIn range: NSRange, replacementString string: String) -> Bool {
            guard parent.maxLength > 0 else { return true }
            let current = (textField.text ?? "") as NSString
            let next = current.replacingCharacters(in: range, with: string) as NSString
            return next.length <= parent.maxLength
        }

        func textFieldShouldReturn(_ f: UITextField) -> Bool {
            guard parent.enabled else { return false }
            parent.onSend()
            return false
        }
    }
}
