import SwiftUI

/// 线上商店：顶部看金币 / 点卷和排行榜入口，中间分类横滑，下面是商品列表。
/// 商品和价格都由服务端的 `plugins/LinuxAPP/shop.yml` 决定，这里只负责显示和下单。
struct ShopView: View {
    @EnvironmentObject var store: AppState

    @State private var snap: Map = [:]
    @State private var cat = ""
    @State private var busyId = ""
    @State private var shopSeq = 0
    @State private var msg = ""
    @State private var showRank = false
    @State private var loaded = false

    private var accent: Color { store.accent.color }
    private var cats: [Map] { snap.a("categories") }
    private var items: [Map] { snap.a("items") }
    private var bal: Map { snap.m("balance") }

    private var shown: [Map] {
        cat.isEmpty ? items : items.filter { $0.s("category") == cat }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                header
                catRow
                if !loaded {
                    tip("正在读取商品…")
                } else if shown.isEmpty {
                    tip("这个分类还没有商品")
                } else {
                    ForEach(Array(shown.enumerated()), id: \.offset) { it in
                        card(it.element)
                    }
                }
                stockEntry
                if !msg.isEmpty {
                    Text(msg).font(.system(size: 12)).foregroundColor(.red)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                tip("买东西直接从点卷 / 金币里扣，失败会自动退回。买完立刻生效，不用重启服务器。")
                Spacer().frame(height: 90)
            }
            .padding(.horizontal, 16)
            .padding(.top, 6)
        }
        .onAppear { load() }
        .sheet(isPresented: $showRank) { RankSheet().environmentObject(store) }
    }

    // MARK: - 顶部

    private var header: some View {
        HStack(spacing: 18) {
            VStack(alignment: .leading, spacing: 3) {
                Text("金币").font(.system(size: 12)).foregroundColor(DS.muted)
                Text("🪙 " + Fmt.short(coins))
                    .font(.system(size: 19, weight: .bold)).foregroundColor(DS.text)
            }
            VStack(alignment: .leading, spacing: 3) {
                Text("点卷").font(.system(size: 12)).foregroundColor(DS.muted)
                Text("💎 " + Fmt.short(Double(points)))
                    .font(.system(size: 19, weight: .bold)).foregroundColor(DS.text)
            }
            Spacer()
            Button { showRank = true } label: {
                Image(systemName: "trophy.fill")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(accent)
                    .frame(width: 38, height: 38)
                    .background(accent.opacity(0.14))
                    .clipShape(Circle())
            }
            .buttonStyle(PlainButtonStyle())
        }
        .padding(14)
        .background(DS.card)
        .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
    }

    private var coins: Double {
        if bal["coins"] != nil { return bal.d("coins") }
        return store.coins
    }

    private var points: Int {
        if bal["points"] != nil { return bal.i("points") }
        return store.points
    }

    private var catRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                chip("", "全部")
                ForEach(Array(cats.enumerated()), id: \.offset) { it in
                    chip(it.element.s("id"), (it.element.s("icon") + " " + it.element.s("name")).trimmingCharacters(in: .whitespaces))
                }
            }
            .padding(.vertical, 2)
        }
    }

    private func chip(_ id: String, _ text: String) -> some View {
        Button { cat = id } label: {
            Text(text)
                .font(.system(size: 13, weight: .semibold))
                .padding(.horizontal, 14).padding(.vertical, 8)
                .background(cat == id ? accent : DS.card)
                .foregroundColor(cat == id ? .white : DS.text)
                .clipShape(Capsule())
        }
        .buttonStyle(PlainButtonStyle())
    }

    // MARK: - 商品

    private func card(_ it: Map) -> some View {
        let locked = it.b("locked")
        let maxed = it.b("maxed")
        let canBuy = it.b("canBuy", true) && !locked
        let busy = busyId == it.s("id")
        return HStack(spacing: 12) {
            Text(it.s("icon", "📦"))
                .font(.system(size: 24))
                .frame(width: 42, height: 42)
                .background(DS.chip)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            VStack(alignment: .leading, spacing: 3) {
                Text(it.s("name")).font(.system(size: 15, weight: .semibold)).foregroundColor(DS.text)
                if !it.s("desc").isEmpty {
                    Text(it.s("desc")).font(.system(size: 12)).foregroundColor(DS.muted)
                        .fixedSize(horizontal: false, vertical: true)
                }
                if !it.s("note").isEmpty {
                    Text(it.s("note")).font(.system(size: 11)).foregroundColor(DS.muted)
                }
                if it.i("limit") > 0 {
                    Text("已买 \(it.i("bought")) / \(it.i("limit"))")
                        .font(.system(size: 11)).foregroundColor(DS.muted)
                }
                if !it.s("lockedReason").isEmpty {
                    Text(it.s("lockedReason")).font(.system(size: 11)).foregroundColor(.orange)
                }
            }
            Spacer(minLength: 6)
            if locked {
                tag("不可购买")
            } else if maxed {
                tag("已买满")
            } else {
                Button { buy(it.s("id")) } label: {
                    Text(busy ? "…" : price(it))
                        .font(.system(size: 13, weight: .semibold))
                        .lineLimit(1)
                        .frame(width: 104, height: 38)
                        .background(canBuy ? accent : DS.chip)
                        .foregroundColor(canBuy ? .white : DS.muted)
                        .clipShape(Capsule())
                }
                .buttonStyle(PlainButtonStyle())
                .disabled(!canBuy || !busyId.isEmpty)
            }
        }
        .padding(14)
        .background(DS.card)
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .opacity(canBuy || locked ? 1 : 0.65)
    }

    private func tag(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 12, weight: .semibold))
            .foregroundColor(DS.muted)
            .lineLimit(1)
            .minimumScaleFactor(0.8)
            .frame(width: 104, height: 38)
            .overlay(Capsule().stroke(DS.chip, lineWidth: 1))
    }

    private func price(_ it: Map) -> String {
        let v = Fmt.short(Double(it.i("price")))
        return (it.s("currency", "points") == "coins" ? "🪙 " : "💎 ") + v
    }

    private func tip(_ text: String) -> some View {
        Text(text)
            .font(.system(size: 12)).foregroundColor(DS.muted)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.vertical, 6)
    }

    // MARK: - 股市（商店二级页）

    private var stockEntry: some View {
        NavigationLink(destination: StockView()) {
            HStack(spacing: 12) {
                Text("📈").font(.system(size: 22))
                    .frame(width: 42, height: 42)
                    .background(DS.chip)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                VStack(alignment: .leading, spacing: 3) {
                    Text("交易所 · 股市").font(.system(size: 15, weight: .semibold)).foregroundColor(DS.text)
                    Text("看行情、买卖份额，盈亏自负").font(.system(size: 12)).foregroundColor(DS.muted)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .font(.system(size: 13, weight: .semibold)).foregroundColor(DS.muted)
            }
            .padding(14)
            .background(DS.card)
            .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        }
        .buttonStyle(PlainButtonStyle())
    }

    // MARK: - 数据

    private func load() {
        shopSeq += 1
        let seq = shopSeq
        Task {
            do {
                let r = try await APIClient.shared.get("/api/shop")
                let d = (r["data"] as? Map) ?? r
                DispatchQueue.main.async {
                    guard seq == self.shopSeq else { return }
                    self.snap = d
                    self.loaded = true
                    if self.cat.isEmpty, let first = self.cats.first {
                        self.cat = first.s("id")
                    }
                }
            } catch {
                DispatchQueue.main.async {
                    self.loaded = true
                    self.msg = NetMsg.zh(error)
                }
            }
        }
    }

    private func buy(_ id: String) {
        guard !id.isEmpty else { return }
        busyId = id
        msg = ""
        Task {
            do {
                let r = try await APIClient.shared.post("/api/shop/buy", ["id": id, "qty": 1])
                let ok = (r["ok"] as? Bool) ?? false
                let text = (r["message"] as? String) ?? (ok ? "购买成功" : "购买失败")
                let d = r["data"] as? Map
                DispatchQueue.main.async {
                    self.busyId = ""
                    if !ok { self.msg = text }
                    if let nd = d { self.snap = nd }
                }
                // 买完再拉一次最新状态：连点 / 并发时界面不会停在旧快照上
                self.load()
                store.toast(text)
                await store.loadMe()
            } catch {
                DispatchQueue.main.async {
                    self.busyId = ""
                    self.msg = NetMsg.zh(error)
                }
            }
        }
    }
}
