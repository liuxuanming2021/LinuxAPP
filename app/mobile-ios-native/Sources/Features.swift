import SwiftUI
import Foundation

/// 功能层：把「头衔 / 队伍 / 管理 / 举报 / 转账」这些接口都收在这里，
/// 视图只读 @Published、只调方法，不直接摸网络。
/// 全部按 iOS 13 写法：async 用 Task { } 包，回调统一 onMain。
extension AppState {

    // MARK: - 提示

    func toast(_ text: String) {
        let t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !t.isEmpty else { return }
        // 普通玩家没有 /api/admin/* 权限：这种拒绝不弹给用户，顺手把管理入口关掉
        if t.contains("没有管理权限") {
            if canManage { onMain { self.caps["view"] = false } }
            return
        }
        onMain {
            self.toastText = t
            self.toastSeq += 1
        }
    }

    // MARK: - 头衔

    func loadTitles() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/titles")
                guard r.b("ok") else { return self.toast(r.s("message", "读不到头衔")) }
                let d = r.m("data")
                self.onMain { self.applyTitles(d) }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    /// /api/titles 的 data 里：`active` 是当前头衔 id（字符串），
    /// `activeTitle` 是整条头衔对象（不是字符串）——以前当成字符串读，结果永远显示「还没戴头衔」
    func applyTitles(_ d: Map) {
        titles = d.a("titles")
        activeTitleId = d.s("active")
        let active = d.m("activeTitle")
        let display = active.s("display", active.s("id", activeTitleId))
        activeTitle = display
        titleUnlocked = d.i("unlockedCount")
        titleTotal = d.i("total")
    }

    func equipTitle(_ id: String?) {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/titles", ["id": id ?? ""])
                self.toast(r.s("message", r.b("ok") ? "已更换头衔" : "换不了"))
                if let d = r["data"] as? Map {
                    self.onMain { self.applyTitles(d) }
                }
                self.loadMeSoon()
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    // MARK: - 队伍

    func loadTeam() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/team")
                guard r.b("ok") else { return self.toast(r.s("message", "读不到队伍")) }
                self.onMain {
                    self.teamAvailable = r.b("available")
                    self.myTeams = r.a("myTeams")
                    self.serverTeams = r.a("teams")
                    self.teamId = self.myTeams.first?.s("id") ?? ""
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    /// action: create / join / apply / leave / disband / kick / invite / transfer / tag / chat / decide / land
    func teamAct(_ action: String, arg: String = "", team: String = "",
                 accept: Bool = false, on: Bool? = nil) {
        Task {
            var body: Map = ["action": action, "arg": arg, "team": team]
            if accept { body["accept"] = "1" }
            if let on = on { body["on"] = on ? "1" : "0" }
            do {
                let r = try await APIClient.shared.post("/api/team", body)
                self.toast(r.s("message", r.b("ok") ? "完成" : "失败"))
                if r.b("ok") { self.loadTeam(); self.loadMeSoon() }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    // MARK: - 管理：玩家

    func searchPlayers(_ q: String) {
        let key = q.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !key.isEmpty else { return toast("先写个名字") }
        Task {
            do {
                let r = try await APIClient.shared.get("/api/admin/players?q=\(self.esc(key))")
                self.onMain { self.searchResults = r.a("hits").isEmpty ? r.a("players") : r.a("hits") }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func loadPlayerDetail(_ name: String) {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/admin/player?name=\(self.esc(name))")
                guard r.b("ok") else { return self.toast(r.s("message", "读不到这个玩家")) }
                self.onMain {
                    self.detail = r.m("data")
                    self.detailName = name
                    self.detailPenalties = r.m("penalties")
                    self.detailReports = r.a("reports")
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func penalty(op: String, type: String, name: String, minutes: Int = 0, reason: String = "") {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/penalty", [
                    "op": op, "type": type, "name": name,
                    "minutes": minutes, "reason": reason
                ])
                self.toast(r.s("message", r.b("ok") ? "已执行" : "失败"))
                if r.b("ok") {
                    self.loadPlayerDetail(name)
                    self.loadPenalties()
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func loadPenalties() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/admin/penalties")
                self.onMain { self.penalties = r.a("penalties") }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    // MARK: - 管理：举报

    func loadAdminReports(_ filter: String = "") {
        let f = filter.isEmpty ? self.reportFilter : filter
        Task {
            do {
                let r = try await APIClient.shared.get("/api/admin/reports?filter=\(self.esc(f))")
                self.onMain {
                    self.adminReports = r.a("reports")
                    self.reportTotal = r.i("count")
                    self.reportHandled = r.i("handledCount")
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func handleReport(op: String, id: Int, note: String = "") {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/report",
                                                        ["op": op, "id": id, "note": note])
                self.toast(r.s("message", r.b("ok") ? "已处理" : "失败"))
                if r.b("ok") { self.loadAdminReports(self.reportFilter) }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    // MARK: - 管理：假人

    func loadFakes() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/admin/fakes")
                self.onMain {
                    self.fakesAvailable = r.b("available")
                    self.fakes = r.a("fakes")
                    self.fakeSettings = r.m("settings")
                    let gm = self.fakeSettings.s("gamemode", "CREATIVE")
                    self.fakeGamemode = gm.isEmpty ? "CREATIVE" : gm
                    self.fakeInvuln = self.fakeSettings.b("invulnerable")
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func fakeOp(_ op: String, name: String = "", key: String = "", on: Bool? = nil) {
        Task {
            var body: Map = ["op": op]
            if !name.isEmpty { body["name"] = name }
            if !key.isEmpty { body["key"] = key }
            if let on = on { body["on"] = on ? "1" : "0" }
            do {
                let r = try await APIClient.shared.post("/api/admin/fake", body)
                self.toast(r.s("message", r.b("ok") ? "完成" : "失败"))
                if r.b("ok") { self.loadFakes() }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    // MARK: - 玩家侧：反馈（举报玩家 / 问题反馈 / 建议）

    func loadMyReports() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/reports")
                self.onMain {
                    self.reportsAvailable = r.b("available")
                    self.myReports = r.a("reports")
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func submitReport(kind: String, target: String, reason: String) {
        let k = (kind == "report" || kind == "feedback") ? kind : "bug"
        let t = target.trimmingCharacters(in: .whitespacesAndNewlines)
        let w = reason.trimmingCharacters(in: .whitespacesAndNewlines)
        if k == "report" && t.isEmpty { return toast("先写要举报谁") }
        if w.isEmpty { return toast(k == "report" ? "写一下举报理由" : "把情况写清楚再提交") }
        Task {
            do {
                let r = try await APIClient.shared.post("/api/report", ["kind": k, "target": k == "report" ? t : "", "reason": w])
                self.toast(r.s("message", r.b("ok") ? "已提交" : "提交失败"))
                if r.b("ok") { self.loadMyReports() }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    // MARK: - 转账

    func loadTransfer() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/transfer")
                self.onMain {
                    self.transferAvailable = r.b("available")
                    self.coins = r.d("coins")
                    self.points = r.i("points")
                    self.hasCoins = r["coins"] != nil
                    self.hasPoints = r["points"] != nil
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func transfer(type: String, target: String, amount: Double, done: @escaping (String) -> Void) {
        let t = target.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.isEmpty { return done("要转给谁？") }
        if amount <= 0 { return done("金额要大于 0") }
        if t.lowercased() == self.name.lowercased() { return done("不能转给自己") }
        Task {
            do {
                let r = try await APIClient.shared.post("/api/transfer",
                                                        ["type": type, "target": t, "amount": amount])
                let msg = r.s("message", r.b("ok") ? "已转账" : "转账失败")
                self.toast(msg)
                if r.b("ok") { self.loadTransfer(); self.loadMeSoon() }
                done(msg)
            } catch { done(NetMsg.zh(error)) }
        }
    }


    // MARK: - 管理：管理层名单

    func loadStaff() {
        // 没管理权限就别发这个请求：服务端会回 403「没有管理权限」，弹出来像报错
        guard canManage else { return }
        Task {
            do {
                let r = try await APIClient.shared.get("/api/admin/staff")
                self.onMain { self.staff = r.a("staff") }
            } catch {
                // 权限中途被撤（比如刚被降级）时也别再弹，等下次 /api/me 刷新身份
                if self.canManage { self.toast(NetMsg.zh(error)) }
            }
        }
    }

    // MARK: - 管理：封禁 / 解封

    func ban(_ name: String, reason: String, minutes: Int) {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/ban", [
                    "name": name, "reason": reason, "minutes": minutes
                ])
                self.toast(r.s("message", r.b("ok") ? "已封禁" : "封禁失败"))
                if r.b("ok") { self.loadPlayerDetail(name); self.loadPenalties() }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func unban(_ name: String) {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/unban", ["name": name])
                self.toast(r.s("message", r.b("ok") ? "已解封" : "解封失败"))
                if r.b("ok") { self.loadPlayerDetail(name) }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    // MARK: - 管理：玩家充值（金币 / 点卷）

    func recharge(_ name: String, currency: String, amount: Double) {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/recharge", [
                    "name": name, "currency": currency, "amount": amount
                ])
                self.toast(r.s("message", r.b("ok") ? "充值成功" : "充值失败"))
                if r.b("ok") { self.loadPlayerDetail(name) }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    // MARK: - 管理：假人设置（gamemode / invulnerable）

    private func fakeSet(key: String, value: String) {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/fake",
                                                        ["op": "set", "key": key, "value": value])
                self.toast(r.s("message", r.b("ok") ? "已保存" : "改不了"))
                if r.b("ok") {
                    // 服务端改的是"新召唤的假人生效"，已经在场的要重生一次才会真的换模式 / 变无敌
                    await self.respawnAllFakes()
                    self.loadFakes()
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    /// 把所有假人各重生一次（改了游戏模式 / 无敌之后）
    func respawnAllFakes() async {
        let names = fakes.compactMap { $0.s("name").isEmpty ? nil : $0.s("name") }
        for n in names {
            _ = try? await APIClient.shared.post("/api/admin/fake", ["op": "respawn", "name": n])
        }
    }

    func setFakeInvulnerable(_ on: Bool) {
        fakeInvuln = on          // 先动 UI
        fakeSet(key: "invulnerable", value: on ? "true" : "false")
    }

    func setFakeGamemode(_ mode: String) {
        fakeGamemode = mode
        fakeSet(key: "gamemode", value: mode)
    }

    // MARK: - 管理：控制台 / su

    func runCommand(_ cmd: String, su: Bool) {
        let c = cmd.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !c.isEmpty else { return }
        Task {
            do {
                let r = try await APIClient.shared.post(su ? "/api/admin/su" : "/api/admin/exec",
                                                        ["command": c])
                let lines = (r["output"] as? [String]) ?? []
                let msg = r.s("message")
                let body = lines.joined(separator: "\n")
                self.onMain {
                    self.suOk = r.b("ok")
                    if msg.isEmpty { self.suOutput = body }
                    else if body.isEmpty { self.suOutput = msg }
                    else { self.suOutput = msg + "\n" + body }
                }
            } catch {
                self.onMain { self.suOk = false; self.suOutput = NetMsg.zh(error) }
            }
        }
    }

    /// 服务器插件版本与名字（/api/health 免加密）
    func loadHealth() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/health")
                self.onMain {
                    let v = r.s("version")
                    if !v.isEmpty { self.serverVersion = v }
                    let n = r.s("name")
                    if !n.isEmpty { self.serverName = n }
                }
            } catch { }
        }
    }

    // MARK: - 小工具

    func loadMeSoon() {
        Task { await self.loadMe() }
    }

    func esc(_ s: String) -> String {
        s.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? s
    }

    // MARK: - LinuxSpawn（刷怪频率，服务器可选联动）

    func loadSpawn() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/admin/spawn")
                self.onMain {
                    self.spawnAvailable = r.b("available")
                    self.spawnInfo = r.m("data")
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func setSpawn(world: String, category: String, value: Double) {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/spawn", [
                    "action": "set", "world": world, "category": category, "value": value
                ])
                self.onMain {
                    self.toast(r.s("message", "已改"))
                    self.spawnInfo = r.m("data")
                }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func cleanSpawn(world: String) {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/spawn", ["action": "clean", "world": world])
                self.onMain { self.toast(r.s("message", "已开始清理")) }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }

    func reloadSpawn() {
        Task {
            do {
                let r = try await APIClient.shared.post("/api/admin/spawn", ["action": "reload"])
                self.onMain { self.toast(r.s("message", "已重载")) }
            } catch { self.toast(NetMsg.zh(error)) }
        }
    }
}

extension AppState {
    func loadStock(_ done: (() -> Void)? = nil) {
        Task {
            do {
                let d = try await APIClient.shared.get("/api/stock")
                self.onMain {
                    self.stockAvailable = d.b("available")
                    self.stockData = d.m("data")
                    done?()
                }
            } catch {
                self.onMain {
                    self.toast(NetMsg.zh(error))
                    done?()
                }
            }
        }
    }

    func stockAction(_ body: Map, done: @escaping (String?) -> Void) {
        Task {
            do {
                let m = try await APIClient.shared.post("/api/stock", body)
                self.onMain {
                    self.stockData = m.m("data")
                    done(m.b("ok") ? nil : m.s("message"))
                }
            } catch {
                self.onMain { done(NetMsg.zh(error)) }
            }
        }
    }

    /// 排行榜：type = coins / points / stock / level，缺省 coins。
    /// 服务端返回 {ok, type, time, available, list:[{name, value}]}，
    /// LinuxShop 没装时 coins/points/stock 的 list 是空的、available = false。
    func loadRank(_ type: String? = nil, done: (() -> Void)? = nil) {
        var t = type ?? rankType
        if t.isEmpty { t = "coins" }
        Task {
            do {
                let r = try await APIClient.shared.get("/api/rank?type=" + t)
                self.onMain {
                    self.rankType = r.s("type", t)
                    self.rankAvailable = r.b("available", true)
                    self.rankList = r.a("list")
                    self.rankTime = r.d("time")
                    done?()
                }
            } catch {
                self.onMain {
                    self.rankList = []
                    self.toast(NetMsg.zh(error))
                    done?()
                }
            }
        }
    }
}
