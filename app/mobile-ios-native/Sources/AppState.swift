import Foundation
import SwiftUI

struct ChatMessage: Identifiable {
    let id: Int
    let name: String
    let text: String
    let source: String
    let channel: String
    let time: Date
}

/// LinuxFriend 好友（仅服务端已接受的好友）。
struct PrivateFriend: Identifiable, Equatable {
    let id: String
    let name: String
    let online: Bool
    let lastText: String
    let lastTime: Double
    let lastFrom: String
}

struct OnlinePlayer: Identifiable {
    let id: String
    let role: String
    var level: Int = 0
    var world: String = ""
}

/// 全局状态。
/// iOS 13 没有 @StateObject / .task，所以用单例 + environmentObject 注入，
/// 所有网络回调都切回主线程再改 @Published，避免 UI 在后台线程刷新。
final class AppState: ObservableObject {
    static let shared = AppState()

    // 登录态
    @Published var loggedIn = false
    @Published var serverText = UserDefaults.standard.string(forKey: "server") ?? "https://api.nalxer.top:49283"
    @Published var name = ""
    @Published var role = "player"
    @Published var caps: [String: Bool] = [:]
    @Published var busy = false
    @Published var errorText: String?
    /// 服务端要求升级 App 时的提示（非空时登录页会显示「去下载」按钮）
    @Published var upgradeNotice = ""

    // 我的
    @Published var coins: Double = 0
    @Published var points: Int = 0
    @Published var level: Int = 0
    @Published var teamName: String = ""
    @Published var hasCoins = false
    @Published var hasPoints = false
    @Published var expPct: Double = 0      // 0~1，当前等级内的进度
    @Published var expInto = 0             // 当前等级已获得的经验
    @Published var expNext = 0             // 升到下一级需要的经验
    @Published var expTotal = 0            // 总经验
    @Published var checkInDays = 0
    @Published var signedToday = false
    @Published var signStreak = 0
    @Published var buffAuto = false
    @Published var buffDouble = false
    @Published var buffAutoLeft = ""
    @Published var buffDoubleLeft = ""

    // 社交
    /// world / team。切频道先清空，否则会先看到上一个频道的消息（队伍频道"乱跳"就是这个）
    @Published var chatSince = 0
    @Published var channel = "world" {
        didSet {
            if oldValue != channel {
                messages = []
                chatSince = 0
            }
        }
    }
    @Published var messages: [ChatMessage] = []
    @Published var online: [OnlinePlayer] = []

    // 私聊（与公屏/队伍消息完全分开；切换好友时用 epoch 丢弃旧请求）
    @Published var privateFriends: [PrivateFriend] = []
    @Published var privateLoaded = false
    @Published var privateAvailable = false
    @Published var privateFriendsError = ""
    @Published var privateFriend = ""
    @Published var privateMessages: [ChatMessage] = []
    @Published var privateFriendOnline = false
    @Published var privateSince = 0
    @Published var privateThreadLoaded = false
    @Published var privateError = ""
    @Published var privateSendError = ""
    @Published var privateSending = false
    @Published var privateDraft = ""
    private var privateEpoch = 0
    private var privateThreadBusyEpoch = -1
    private var privateFriendsBusy = false
    private var privateFriendsGeneration = 0
    // 好友列表和私聊线程各自轮询，在线状态分别记录后取交集，避免较旧的响应重新放开已离线的输入框。
    private var privateListOnline = false
    private var privateThreadOnline = false

    // 主题（选过的颜色存本地，冷启动要还原）
    @Published var accent: DS.Accent = .sky {
        didSet { UserDefaults.standard.set(accent.rawValue, forKey: "accent") }
    }

    /// 冷启动时先等 restore() 有结果，避免"明明登录了却闪一下登录页"
    @Published var booting = true

    // 提示条：发一条就把 seq +1，视图监听它弹提示
    @Published var toastText = ""
    @Published var toastSeq = 0
    @Published var marketAlert = ""
    @Published var marketAlertSeq = 0
    private var lastAlertId = 0

    // 头衔
    @Published var titles: [Map] = []
    @Published var activeTitle = ""      // 显示用的名字，比如「元老」
    @Published var activeTitleId = ""    // 服务端 data.active（小写 id）
    @Published var titleUnlocked = 0
    @Published var titleTotal = 0

    // 头像 / 身份 / 头衔 / 服务器版本
    @Published var uuid = ""
    @Published var titleName = ""
    @Published var teamTag = ""
    @Published var secure = false
    @Published var serverVersion = ""
    @Published var serverName = "LinuxAPP"

    // 禁言（游戏里被禁言，App 里也不能说话）
    @Published var muted = false
    @Published var mutePermanent = false
    @Published var muteLeft = 0          // 剩余秒数（服务端给的那一刻）
    @Published var muteUntil: Date?      // 本地换算出的解禁时间

    /// 现在的剩余秒数；<0 表示永久
    var muteRemaining: Int {
        if !muted { return 0 }
        if mutePermanent { return -1 }
        guard let until = muteUntil else { return muteLeft }
        return max(0, Int(until.timeIntervalSinceNow.rounded()))
    }

    var muteText: String {
        let left = muteRemaining
        if left < 0 { return "你已被禁言，剩余时间：永久" }
        if left <= 0 { return "你已被禁言" }
        if left >= 3600 {
            let h = left / 3600
            let m = Int(ceil(Double(left % 3600) / 60.0))
            return "你已被禁言，剩余时间：" + String(h) + " 小时" + (m > 0 ? " " + String(m) + " 分钟" : "")
        }
        if left >= 60 {
            let m = left / 60
            let sec = left % 60
            return "你已被禁言，剩余时间：" + String(m) + " 分" + (sec > 0 ? " " + String(sec) + " 秒" : "")
        }
        return "你已被禁言，剩余时间：" + String(left) + " 秒"
    }

    func applyMute(_ r: [String: Any]) {
        let m = (r["muted"] as? Bool) ?? false
        let perm = (r["mutePermanent"] as? Bool) ?? false
        let left = num(r["muteLeft"])
        self.onMain {
            self.muted = m
            self.mutePermanent = perm
            self.muteLeft = Int(left)
            if m && !perm && left > 0 {
                self.muteUntil = Date().addingTimeInterval(left)
            } else {
                self.muteUntil = nil
            }
        }
    }

    // 队伍
    @Published var teamId = ""
    @Published var teamAvailable = false
    @Published var myTeams: [Map] = []
    @Published var serverTeams: [Map] = []

    // 管理：玩家 / 反馈 / 惩罚 / 假人
    @Published var searchResults: [Map] = []
    @Published var detail: Map = [:]
    @Published var detailName = ""
    @Published var detailPenalties: Map = [:]
    @Published var detailReports: [Map] = []
    @Published var penalties: [Map] = []
    @Published var adminReports: [Map] = []
    @Published var reportFilter = "all"
    @Published var reportTotal = 0
    @Published var reportHandled = 0
    @Published var fakes: [Map] = []
    @Published var fakeSettings: Map = [:]
    /// UI 上的即时值：点开关立刻变，不等网络回来，否则看起来"点了没反应"
    @Published var fakeGamemode = "CREATIVE"
    @Published var fakeInvuln = false
    @Published var fakesAvailable = false
    @Published var spawnAvailable = false
    @Published var spawnInfo: Map = [:]
    @Published var stockAvailable = false
    @Published var stockData: Map = [:]
    // 排行榜：type = coins / points / stock / level
    @Published var rankType = "coins"
    @Published var rankList: [Map] = []
    @Published var rankAvailable = true
    @Published var rankTime: Double = 0
    @Published var staff: [Map] = []
    // 当前底部页签（0 我的 / 1 社交 / 2 头衔 / 3 管理 / 5 股市 / 6 排行榜 / 4 设置）
    @Published var tabIndex = 0
    // 多服务器（最多 5 台，可切换）
    @Published var multiServer = UserDefaults.standard.bool(forKey: "multiServer")
    @Published var servers: [[String: String]] = []
    @Published var activeServer = 0
    // 提醒开关
    @Published var notifyInApp = UserDefaults.standard.object(forKey: "notifyInApp") as? Bool ?? true
    @Published var notifyOut = UserDefaults.standard.object(forKey: "notifyOut") as? Bool ?? true
    @Published var adminTab = 0            // 当前管理页签（0 在线 / 1 玩家 / 2 反馈 / 3 惩罚 / 4 假人 / 5 控制台）
    @Published var suOutput = ""
    // Linux 系插件（只有 Linux582021 能看到）
    @Published var linuxPlugins: [Map] = []
    @Published var linuxAvailable = false
    @Published var linuxConfigOpen = false
    @Published var linuxConfigName = ""
    @Published var linuxConfigText = ""
    @Published var linuxConfigPath = ""
    @Published var linuxConfigSize = 0
    @Published var suOk = true

    // 玩家侧反馈（举报玩家 / 问题反馈 / 建议）
    @Published var myReports: [Map] = []
    @Published var reportsAvailable = false
    @Published var reportKind = "bug"     // report / bug / feedback

    // 转账
    @Published var transferAvailable = false

    /// 角色英文 key → 中文（服务端 login 返回的是 owner / coowner / admin / moderator / player）
    var roleText: String { AppState.roleLabel(role) }

    /// 服务端有的地方给英文 key（owner/coowner/…），有的地方已经给中文，统一翻成中文
    static func roleLabel(_ raw: String) -> String {
        let t = raw.trimmingCharacters(in: .whitespaces)
        switch t.lowercased() {
        case "owner", "su": return "服主"
        case "coowner", "co-owner": return "副服主"
        case "mayor": return "市长"
        case "admin": return "管理员"
        case "moderator": return "协管"
        case "player": return "玩家"
        default: return t.isEmpty ? "玩家" : t
        }
    }

    var canManage: Bool { caps["view"] == true }
    var canMute: Bool { caps["mute"] == true }
    var canBan: Bool { caps["ban"] == true }
    var canFake: Bool { caps["fake"] == true }
    var canSu: Bool { caps["su"] == true }
    var isModeratorOnly: Bool { canManage && !canBan }

    init() {
        if let raw = UserDefaults.standard.string(forKey: "accent"),
           let a = DS.Accent(rawValue: raw) { accent = a }
        applyServer()
        loadServers()
        NotificationCenter.default.addObserver(forName: APIClient.outdatedNote, object: nil, queue: .main) { [weak self] note in
            guard let self = self else { return }
            let msg = (note.object as? String) ?? "App 版本过低，请升级后重新登录"
            self.upgradeNotice = msg
            self.errorText = msg
            if self.loggedIn {
                self.logout()
            } else {
                APIClient.shared.setToken(nil)
                UserDefaults.standard.removeObject(forKey: "token")
            }
        }
    }

    func onMain(_ work: @escaping () -> Void) {
        if Thread.isMainThread { work() } else { DispatchQueue.main.async(execute: work) }
    }

    func bootstrap() { applyServer() }

    // MARK: 服务器地址

    func applyServer() {
        var s = serverText.trimmingCharacters(in: .whitespacesAndNewlines)
        if s.isEmpty { s = "https://api.nalxer.top:49283" }
        if !s.lowercased().hasPrefix("http") { s = "https://" + s }
        serverText = s
        UserDefaults.standard.set(s, forKey: "server")
        APIClient.shared.base = URL(string: s)
    }

    // MARK: 登录

    func login(name: String, password: String, done: @escaping (String?) -> Void) {
        applyServer()
        onMain { self.busy = true; self.errorText = nil }

        Task {
            do {
                try await APIClient.shared.handshake()
                self.onMain { self.secure = APIClient.shared.encrypted }
                let r = try await APIClient.shared.post("/api/login",
                                                       ["name": name, "password": password,
                                                        "ver": APIClient.appVersion])
                guard (r["ok"] as? Bool) == true, let token = r["token"] as? String else {
                    let msg = (r["message"] as? String) ?? "登录失败"
                    self.onMain { self.busy = false; self.errorText = msg; done(msg) }
                    return
                }
                APIClient.shared.setToken(token)
                let outdatedMsg = (r["outdated"] as? Bool) == true
                    ? ((r["outdatedMessage"] as? String) ?? "你的 App 版本太低了，请更新到最新版")
                    : ""
                if !outdatedMsg.isEmpty { self.onMain { self.upgradeNotice = outdatedMsg } }
                UserDefaults.standard.set(token, forKey: "token")
                self.saveToken(token, for: self.serverText)

                self.onMain {
                    self.name = (r["name"] as? String) ?? name
                    self.role = (r["role"] as? String) ?? "player"
                    if let c = r["caps"] as? [String: Bool] { self.caps = c }
                    self.resetPrivateState()
                    self.loggedIn = true
                    self.busy = false
                    done(nil)
                }
                await self.refreshAll()
                self.startPolling()
            } catch {
                let msg = NetMsg.zh(error)
                self.onMain { self.busy = false; self.errorText = msg; done(msg) }
            }
        }
    }

    func logout() {
        // 退出要让服务端释放令牌，否则第二台设备登录时会被判成"已被占用"
        if let base = APIClient.shared.base,
           let token = UserDefaults.standard.string(forKey: "token"),
           let url = URL(string: "/api/logout", relativeTo: base) {
            var req = URLRequest(url: url)
            req.httpMethod = "POST"
            req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
            req.httpBody = Data("{}".utf8)
            URLSession.shared.dataTask(with: req).resume()
        }
        UserDefaults.standard.removeObject(forKey: "token")
        APIClient.shared.setToken(nil)
        onMain {
            self.loggedIn = false
            self.messages = []
            self.resetPrivateState()
            self.name = ""
            self.caps = [:]
            self.secure = false
        }
    }

    func warmSounds() {
        AlertSound.shared.prepare()
    }

    func restore() async {
        defer { onMain { self.booting = false } }
        guard let token = UserDefaults.standard.string(forKey: "token") else { return }
        APIClient.shared.setToken(token)
        do {
            try await APIClient.shared.handshake()
            self.onMain { self.secure = APIClient.shared.encrypted }
            let me = try await APIClient.shared.get("/api/me")
            guard (me["ok"] as? Bool) == true else { throw APIError.status(401, "") }
            self.onMain {
                self.parseMe(me)
                self.loggedIn = true
            }
            await refreshAll()
            startPolling()
        } catch {
            APIClient.shared.setToken(nil)
            UserDefaults.standard.removeObject(forKey: "token")
        }
    }

    // MARK: 我的

    func refreshAll() async {
        await loadMe()
        await loadChat()
        await loadOnline()
        loadHealth()
    }

    func loadMe() async {
        guard loggedIn else { return }
        do {
            let r = try await APIClient.shared.get("/api/me")
            self.onMain { self.parseMe(r) }
        } catch { }
    }

    /// JSON 里的数字可能是 Int 也可能是 Double，统一转 Double
    private func num(_ v: Any?) -> Double {
        if let d = v as? Double { return d }
        if let i = v as? Int { return Double(i) }
        if let n = v as? NSNumber { return n.doubleValue }
        return 0
    }

    private func parseMe(_ r: [String: Any]) {
        let d = (r["data"] as? [String: Any]) ?? [:]
        if let n = d["name"] as? String, !n.isEmpty { name = n }
        if let ro = r["role"] as? String { role = ro }
        if let c = r["caps"] as? [String: Bool] { caps = c }
        if let c = d["coins"] as? Double { coins = c; hasCoins = true }
        if let p = d["points"] as? Int { points = p; hasPoints = true }
        if let l = d["level"] as? Int { level = l }
        if let t = d["team"] as? String { teamName = t }
        if let t2 = d["teamTag"] as? String { teamTag = t2 }
        if let u = d["uuid"] as? String { uuid = u }
        if let tn = d["titleName"] as? String { titleName = tn }
        if let days = d["checkInDays"] as? Int { checkInDays = days }
        expPct = num(d["exp"])
        expInto = Int(num(d["expIntoLevel"]))
        expNext = Int(num(d["expToNext"]))
        expTotal = Int(num(d["totalExp"]))
        applyMute(r)
    }

    func loadCheckIn() async {
        guard loggedIn else { return }
        do {
            let r = try await APIClient.shared.get("/api/checkin")
            let info = (r["info"] as? [String: Any]) ?? [:]
            let buffs = (r["buffs"] as? [String: Any]) ?? [:]
            let claimed = (info["claimed"] as? Bool) ?? false
            let streak = (info["streak"] as? Int) ?? 0
            let auto = (buffs["auto"] as? Bool) ?? ((info["auto"] as? Bool) ?? false)
            let dbl = (buffs["double"] as? Bool) ?? ((info["double"] as? Bool) ?? false)
            let autoLeft = AppState.buffLeft(buffs, info, "auto")
            let dblLeft = AppState.buffLeft(buffs, info, "double")
            self.onMain {
                self.signedToday = claimed
                self.signStreak = streak
                self.checkInDays = streak
                self.buffAuto = auto
                self.buffDouble = dbl
                self.buffAutoLeft = autoLeft
                self.buffDoubleLeft = dblLeft
            }
        } catch { /* 静默：签到信息拉不到不影响主页面 */ }
    }

    /// 权益剩余时间：优先用服务端给的现成文案（如「29 天 6 小时」），
    /// 没有文案就把秒数自己换算一遍 —— 老服务端只返回秒数。
    static func buffLeft(_ buffs: [String: Any], _ info: [String: Any], _ kind: String) -> String {
        // App 端统一显示成「1.9 天」，所以优先拿秒数自己算，服务端文案只当兜底
        for src in [buffs, info] {
            if let n = src[kind + "_left"] as? NSNumber, n.doubleValue > 0 {
                return secText(n.doubleValue)
            }
            if let n = src[kind + "_left"] as? Double, n > 0 {
                return secText(n)
            }
        }
        for src in [buffs, info] {
            if let t = src[kind + "_left_text"] as? String, !t.isEmpty { return textToDays(t) }
        }
        return ""
    }

    /// App 端统一用「1.9 天」这种天格式（保留 1 位小数）
    static func secText(_ sec: Double) -> String {
        if sec <= 0 { return "" }
        return round1(sec / 86400) + " 天"
    }

    /// 服务端只给了文案（「3 小时」之类）时折算成天
    static func textToDays(_ text: String) -> String {
        let t = text.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return "" }
        var num = ""
        for ch in t {
            if ch.isNumber || ch == "." { num.append(ch) }
            else if !num.isEmpty { break }
        }
        guard let v = Double(num), v > 0 else { return t }
        if t.contains("天") { return round1(v) + " 天" }
        if t.contains("小时") { return round1(v / 24) + " 天" }
        if t.contains("分钟") { return round1(v / 1440) + " 天" }
        return t
    }

    /// 限时头衔剩余时间（until 为毫秒时间戳，0 = 永久）
    static func titleLeft(_ until: Double) -> String {
        if until <= 0 { return "" }
        return secText((until - Date().timeIntervalSince1970 * 1000) / 1000)
    }

    /// 保留 1 位小数：2.0 / 5.5 / 12.3
    static func round1(_ v: Double) -> String {
        let r = (v * 10).rounded() / 10
        return String(format: "%.1f", r <= 0 ? 0.1 : r)
    }

    func signIn() {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/checkin", [:])
                let ok = (r["ok"] as? Bool) ?? false
                let msg = (r["message"] as? String) ?? (ok ? "签到成功" : "今天已经签过了")
                self.toast(msg)
                self.onMain { if ok { self.signedToday = true } }
                await self.loadCheckIn()
                self.loadMeAsync()
            } catch {
                self.toast(NetMsg.zh(error))
            }
        }
    }

    private func loadMeAsync() {
        Task { await loadMe() }
    }

    // MARK: 聊天

    private var chatBusy = false

    func loadChat() async {
        // 私聊走独立的状态和接口；公屏 / 队伍频道保持原有逻辑
        if channel == "private" {
            await loadPrivateFriends()
            await loadPrivateChat()
            return
        }
        guard loggedIn, !chatBusy else { return }
        chatBusy = true
        defer { chatBusy = false }
        do {
            var q = "/api/chat?since=\(chatSince)&limit=80"
            if channel == "team" {
                if teamId.isEmpty {
                    // 还没拿到队伍 id 就先问一次，队伍频道必须带 team 参数
                    if let t = try? await APIClient.shared.get("/api/team") {
                        let first = (t.a("myTeams").first)?.s("id") ?? ""
                        let tid = first
                        self.onMain { self.teamId = tid; self.myTeams = t.a("myTeams") }
                        if tid.isEmpty { return }
                        q += "&channel=team&team=" + tid
                    } else {
                        return
                    }
                } else {
                    q += "&channel=team&team=" + teamId
                }
            }
            let r = try await APIClient.shared.get(q)
            applyMute(r)
            guard let arr = r["messages"] as? [[String: Any]] else { return }
            let list: [ChatMessage] = arr.compactMap { m in
                guard let id = m["id"] as? Int else { return nil }
                let t = (m["time"] as? Double) ?? 0
                return ChatMessage(id: id,
                                   name: (m["name"] as? String) ?? "",
                                   text: (m["text"] as? String) ?? "",
                                   source: (m["source"] as? String) ?? "app",
                                   channel: (m["channel"] as? String) ?? "world",
                                   time: Date(timeIntervalSince1970: t / 1000))
            }
            // 服务端已经给了真消息，把本地那条占位的（id = -1）去掉。
            // 内容没变就不动数组，否则 SwiftUI 每 2 秒重排一次，滚动会跳。
            let fresh = list.filter { $0.id != -1 }
            let reset = (r["reset"] as? Bool) ?? false
            let last = (r["last"] as? Int) ?? 0
            self.onMain {
                if let hit = fresh.last(where: { $0.text.contains("股市") && $0.text.contains("突发") }),
                   hit.id != self.lastAlertId {
                    self.lastAlertId = hit.id
                    self.marketAlert = hit.text
                    self.marketAlertSeq += 1
                }
                if reset || self.messages.filter({ $0.id != -1 }).isEmpty {
                    self.messages = fresh
                } else {
                    // 先把我刚发的占位（id = -1）丢掉：服务端已经把它回过来了，
                    // 留着就会"发一条显示两条"。
                    let base = self.messages.filter { m in
                        guard m.id == -1 else { return true }
                        return !fresh.contains { f in
                            f.name.caseInsensitiveCompare(m.name) == .orderedSame
                                && f.text == m.text
                                && f.channel == m.channel
                        }
                    }
                    let known = Set(base.map { $0.id })
                    let add = fresh.filter { f in
                        guard !known.contains(f.id) else { return false }
                        // 同一个人在同一频道、2 秒内发的同样的内容，只留一条
                        return !base.contains { b in
                            b.name.caseInsensitiveCompare(f.name) == .orderedSame
                                && b.text == f.text
                                && b.channel == f.channel
                                && abs(b.time.timeIntervalSince(f.time)) < 2
                        }
                    }
                    self.messages = base
                    if !add.isEmpty {
                        self.messages.append(contentsOf: add)
                        self.remind(add)
                    }
                }
                if self.messages.count > 200 { self.messages.removeFirst(self.messages.count - 200) }
                if last > 0 { self.chatSince = last }
            }
        } catch { }
    }

    func loadOnline() async {
        guard loggedIn else { return }
        do {
            let r = try await APIClient.shared.get("/api/online")
            guard let arr = r["players"] as? [[String: Any]] else { return }
            let list: [OnlinePlayer] = arr.compactMap { p in
                guard let n = p["name"] as? String else { return nil }
                let lv = (p["level"] as? NSNumber)?.intValue ?? (p["level"] as? Int) ?? 0
                let wd = (p["world"] as? String) ?? ""
                return OnlinePlayer(id: n, role: (p["role"] as? String) ?? "player", level: lv, world: wd)
            }
            self.onMain { self.online = list }
        } catch { }
    }

    func send(_ text: String) {
        if channel == "private" {
            sendPrivate(text)
            return
        }
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        // 先把自己刚发的挂上去，等服务端回了再换成真的（不然要等下一轮轮询才看得见）
        let temp = ChatMessage(id: -1, name: name, text: t,
                               source: "app", channel: channel,
                               time: Date())
        onMain { self.messages.append(contentsOf: [temp]) }
        Task {
            do {
                _ = try await APIClient.shared.post("/api/chat", ["text": t, "channel": channel, "team": teamId])
                await self.loadChat()
            } catch {
                let msg = NetMsg.zh(error)
                self.onMain {
                    self.messages.removeAll { $0.id == -1 }
                    self.errorText = msg
                    self.toast(msg)
                }
            }
        }
    }

    // MARK: 私聊

    /// 在好友条中切换会话。旧请求返回时 epoch / friend 已变化，会被丢弃。
    func selectPrivateFriend(_ name: String) {
        if !Thread.isMainThread {
            onMain { self.selectPrivateFriend(name) }
            return
        }
        guard name != privateFriend else { return }
        privateEpoch += 1
        privateThreadBusyEpoch = -1
        privateFriend = name
        privateMessages = []
        privateSince = 0
        privateThreadLoaded = false
        privateError = ""
        privateSendError = ""
        privateSending = false
        privateDraft = ""
        privateListOnline = privateFriends.first(where: { $0.name == name })?.online ?? false
        privateThreadOnline = true
        refreshPrivateOnline()
    }

    private func refreshPrivateOnline() {
        let online = loggedIn && !privateFriend.isEmpty && privateListOnline && privateThreadOnline
        if privateFriendOnline != online { privateFriendOnline = online }
    }

    private func clearPrivateSelection() {
        privateEpoch += 1
        privateThreadBusyEpoch = -1
        privateFriend = ""
        privateMessages = []
        privateSince = 0
        privateThreadLoaded = false
        privateError = ""
        privateSendError = ""
        privateSending = false
        privateDraft = ""
        privateListOnline = false
        privateThreadOnline = false
        privateFriendOnline = false
    }

    /// 退出登录 / 切换账号时清空，避免把上一个账号的私聊缓存带给下一个账号。
    private func resetPrivateState() {
        clearPrivateSelection()
        privateFriendsGeneration += 1
        privateFriendsBusy = false
        privateFriends = []
        privateLoaded = false
        privateAvailable = false
        privateFriendsError = ""
    }

    func loadPrivateFriends() async {
        guard loggedIn, !privateFriendsBusy else { return }
        let gen = privateFriendsGeneration
        privateFriendsBusy = true
        defer {
            if privateFriendsGeneration == gen { privateFriendsBusy = false }
        }
        do {
            let r = try await APIClient.shared.get("/api/friends")
            let available = r.b("available")
            let list: [PrivateFriend] = r.a("friends").compactMap { f in
                let n = f.s("name")
                guard !n.isEmpty else { return nil }
                return PrivateFriend(id: n, name: n, online: f.b("online"),
                                     lastText: f.s("lastText"), lastTime: f.d("lastTime"),
                                     lastFrom: f.s("lastFrom"))
            }
            self.onMain {
                guard self.loggedIn, self.privateFriendsGeneration == gen else { return }
                self.privateLoaded = true
                self.privateAvailable = available
                if self.privateFriendsError != "" { self.privateFriendsError = "" }
                if self.privateFriends != list { self.privateFriends = list }
                if !self.privateFriend.isEmpty {
                    if let f = list.first(where: { $0.name == self.privateFriend }) {
                        self.privateListOnline = f.online
                        self.refreshPrivateOnline()
                    } else {
                        // 好友关系已解除 / 好友功能关闭：立即清空选中会话，禁止继续发送
                        self.clearPrivateSelection()
                    }
                }
            }
        } catch {
            let msg = NetMsg.zh(error)
            self.onMain {
                guard self.loggedIn, self.privateFriendsGeneration == gen else { return }
                self.privateLoaded = true
                self.privateListOnline = false
                self.refreshPrivateOnline()
                if self.privateFriendsError != msg { self.privateFriendsError = msg }
            }
        }
    }

    /// 增量拉取当前选中好友的私聊；接口不可用时仍保留已有历史，只更新错误提示。
    func loadPrivateChat() async {
        guard loggedIn else { return }
        let who = privateFriend
        guard !who.isEmpty else { return }
        let epoch = privateEpoch
        guard privateThreadBusyEpoch != epoch else { return }
        privateThreadBusyEpoch = epoch
        defer {
            if privateThreadBusyEpoch == epoch { privateThreadBusyEpoch = -1 }
        }
        let since = privateSince
        var allowed = CharacterSet()
        allowed.insert(charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~")
        let encoded = who.addingPercentEncoding(withAllowedCharacters: allowed) ?? who
        let q = "/api/chat?channel=private&friend=\(encoded)&since=\(since)&limit=80"
        do {
            let r = try await APIClient.shared.get(q)
            applyMute(r)
            guard let arr = r["messages"] as? [[String: Any]] else { throw APIError.badJSON }
            let list: [ChatMessage] = arr.compactMap { m in
                let id = m.i("id")
                guard id > 0 else { return nil }
                let t = m.d("time")
                return ChatMessage(id: id, name: m.s("name"), text: m.s("text"),
                                   source: m.s("source", "app"),
                                   channel: m.s("channel", "private"),
                                   time: Date(timeIntervalSince1970: t / 1000))
            }
            let reset = r.b("reset")
            let last = r.i("last")
            let online = r.b("friendOnline")
            self.onMain {
                guard self.loggedIn, self.privateEpoch == epoch, self.privateFriend == who else { return }
                self.privateThreadOnline = online
                self.refreshPrivateOnline()
                if !self.privateThreadLoaded { self.privateThreadLoaded = true }
                if !self.privateError.isEmpty { self.privateError = "" }
                if !self.privateSendError.isEmpty && online { self.privateSendError = "" }
                if reset {
                    self.privateMessages = list
                    self.privateSince = last
                } else {
                    if self.privateMessages.isEmpty {
                        self.privateMessages = list
                    } else {
                        let known = Set(self.privateMessages.map { $0.id })
                        let add = list.filter { !known.contains($0.id) }
                        if !add.isEmpty { self.privateMessages.append(contentsOf: add) }
                    }
                    if last > self.privateSince { self.privateSince = last }
                    if self.privateMessages.count > 200 {
                        self.privateMessages.removeFirst(self.privateMessages.count - 200)
                    }
                }
            }
        } catch {
            let msg = NetMsg.zh(error)
            self.onMain {
                guard self.loggedIn, self.privateEpoch == epoch, self.privateFriend == who else { return }
                if !self.privateThreadLoaded { self.privateThreadLoaded = true }
                self.privateThreadOnline = false
                self.refreshPrivateOnline()
                if self.privateError != msg { self.privateError = msg }
            }
        }
    }

    /// 发送私聊（最多 300 字）。仅当已选好友、功能可用、对方在线且自己未被禁言时放行。
    func sendPrivate(_ text: String) {
        if !Thread.isMainThread {
            onMain { self.sendPrivate(text) }
            return
        }
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty, t.utf16.count <= 300 else { return }
        let who = privateFriend
        guard !who.isEmpty, loggedIn, privateAvailable, privateFriendOnline, !muted, !privateSending else { return }
        let epoch = privateEpoch
        privateDraft = ""
        privateSendError = ""
        privateSending = true
        Task {
            do {
                let r = try await APIClient.shared.post("/api/chat", ["text": t, "channel": "private", "friend": who])
                if (r["ok"] as? Bool) == false {
                    throw APIError.status(400, r.s("message", "发送失败"))
                }
                self.onMain {
                    guard self.privateEpoch == epoch else { return }
                    self.privateSending = false
                    self.privateSendError = ""
                }
                await self.loadPrivateChat()
            } catch {
                let msg = NetMsg.zh(error)
                self.onMain {
                    guard self.privateEpoch == epoch else { return }
                    self.privateSending = false
                    self.privateSendError = msg
                    if let api = error as? APIError, case .status(409, _) = api {
                        // 对方刚离线：立即锁住输入并作废可能早于失败发出的线程轮询，再重读一次真实状态。
                        self.privateThreadOnline = false
                        self.refreshPrivateOnline()
                        self.privateEpoch += 1
                        self.privateThreadBusyEpoch = -1
                        Task { await self.loadPrivateChat() }
                    }
                    // 发送失败把原文放回输入框，但不要覆盖用户已输入的新草稿
                    if self.privateDraft.isEmpty { self.privateDraft = t }
                    self.toast(msg)
                }
            }
        }
    }

    private var timer: Timer?
    private var ticks = 0
    private func startPolling() {
        timer?.invalidate()
        ticks = 0
        timer = Timer(timeInterval: 1.5, repeats: true) { [weak self] _ in
            guard let self = self else { return }
            Task {
                await self.loadChat()
                self.ticks += 1
                if self.ticks % 3 == 0 { await self.loadOnline() }
                // 「我的」页的金币点券等级也跟着刷，不用手动下拉
                if self.tabIndex == 0, self.ticks % 2 == 0 { await self.loadMe() }
                // 管理页：当前页的数据跟着一起刷，不用手动点刷新
                if self.canManage {
                    switch self.adminTab {
                    case 0:
                        self.loadStaff()
                    case 2:
                        if self.ticks % 2 == 0 { self.loadAdminReports() }
                    case 3:
                        if self.ticks % 2 == 0 { self.loadPenalties() }
                    case 4:
                        if self.ticks % 4 == 0 { self.loadFakes() }
                    default:
                        break
                    }
                }
            }
        }
        // 默认模式下滚动/弹键盘时定时器会被暂停，这就是"必须手动刷新才有新消息"的根因
        if let t = timer { RunLoop.main.add(t, forMode: .common) }
    }
}
