import SwiftUI

/// 补签日历：和游戏内签到页一样按周排的月历，点一天补签，扣一张补签卡。
struct MakeupSheet: View {
    @EnvironmentObject var store: AppState
    @Environment(\.presentationMode) private var mode

    @State private var year = 0
    @State private var month = 0
    @State private var days: [[String: Any]] = []
    @State private var firstWeekday = 0
    @State private var cards = 0
    @State private var cost = 1
    @State private var maxDays = 0
    @State private var selected = ""
    @State private var msg = ""
    @State private var busy = false

    private var accent: Color { store.accent.color }
    private let week = ["一", "二", "三", "四", "五", "六", "日"]

    var body: some View {
        VStack(spacing: 12) {
            HStack {
                Text("补签日历").font(.system(size: 20, weight: .bold))
                Spacer()
                Button { mode.wrappedValue.dismiss() } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(DS.muted)
                        .frame(width: 30, height: 30)
                        .background(DS.chip)
                        .clipShape(Circle())
                }
                .buttonStyle(PlainButtonStyle())
            }

            HStack {
                Button { shift(-1) } label: {
                    Text("‹ 上个月").font(.system(size: 13, weight: .semibold))
                        .padding(.horizontal, 10).padding(.vertical, 7)
                        .background(DS.chip).clipShape(Capsule())
                }
                .buttonStyle(PlainButtonStyle())
                Spacer()
                Text("\(year) 年 \(month) 月").font(.system(size: 15, weight: .semibold))
                Spacer()
                Button { shift(1) } label: {
                    Text("下个月 ›").font(.system(size: 13, weight: .semibold))
                        .padding(.horizontal, 10).padding(.vertical, 7)
                        .background(DS.chip).clipShape(Capsule())
                }
                .buttonStyle(PlainButtonStyle())
            }
            .foregroundColor(DS.text)

            HStack(spacing: 4) {
                ForEach(week, id: \.self) { w in
                    Text(w).font(.system(size: 11)).foregroundColor(DS.muted)
                        .frame(maxWidth: .infinity)
                }
            }

            VStack(spacing: 6) {
                ForEach(Array(gridRows.enumerated()), id: \.offset) { row in
                    HStack(spacing: 6) {
                        ForEach(Array(row.element.enumerated()), id: \.offset) { item in
                            if let day = item.element {
                                cell(day)
                            } else {
                                Color.clear.frame(maxWidth: .infinity).frame(height: 38)
                            }
                        }
                    }
                }
            }

            Text(hint)
                .font(.system(size: 12)).foregroundColor(DS.muted)
                .frame(maxWidth: .infinity, alignment: .leading)

            if !msg.isEmpty {
                Text(msg).font(.system(size: 13)).foregroundColor(.red)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }

            Button { submit() } label: {
                Text(busy ? "补签中…" : (selected.isEmpty ? "选中日期后补签" : "补签 \(selected)"))
                    .font(.system(size: 16, weight: .semibold))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 13)
                    .background(selected.isEmpty ? DS.chip : accent)
                    .foregroundColor(selected.isEmpty ? DS.muted : .white)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            }
            .buttonStyle(PlainButtonStyle())
            .disabled(selected.isEmpty || busy)

            Spacer()
        }
        .padding(20)
        .background(DS.bg.edgesIgnoringSafeArea(.all))
        .onAppear {
            let d = Date()
            let cal = Calendar.current
            if year == 0 {
                year = cal.component(.year, from: d)
                month = cal.component(.month, from: d)
            }
            load()
        }
    }

    /// iOS 13 没有 LazyVGrid，这里自己按 7 列切行。
    private var gridRows: [[[String: Any]?]] {
        var cells: [[String: Any]?] = []
        if firstWeekday > 0 { for _ in 0..<firstWeekday { cells.append(nil) } }
        for d in days { cells.append(d) }
        var rows: [[[String: Any]?]] = []
        var i = 0
        while i < cells.count {
            let end = min(i + 7, cells.count)
            var row = Array(cells[i..<end])
            while row.count < 7 { row.append(nil) }
            rows.append(row)
            i = end
        }
        return rows
    }

    private var hint: String {
        "每次扣 \(cost) 张补签卡（现有 \(cards) 张，最多补 \(maxDays) 天内的）"
    }

    private func shift(_ delta: Int) {
        var m = month + delta
        var y = year
        if m < 1 { m = 12; y -= 1 }
        if m > 12 { m = 1; y += 1 }
        month = m
        year = y
        selected = ""
        load()
    }

    @ViewBuilder
    private func cell(_ day: [String: Any]) -> some View {
        let state = (day["state"] as? String) ?? ""
        let date = (day["date"] as? String) ?? ""
        let num = (day["day"] as? Int) ?? 0
        let canPick = state == "missed" && ((day["makeup_enabled"] as? Bool) ?? false)
        let isSelected = !date.isEmpty && date == selected
        Text("\(num)")
            .font(.system(size: 13, weight: .semibold))
            .frame(maxWidth: .infinity)
            .frame(height: 38)
            .background(isSelected ? accent : DS.card)
            .foregroundColor(isSelected ? .white : color(state, canPick))
            .overlay(
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .stroke(isSelected ? accent : borderColor(state), lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            .opacity(state == "future" || state == "too-old" ? 0.35 : 1)
            .onTapGesture {
                if canPick {
                    selected = date
                    msg = ""
                }
            }
    }

    private func color(_ state: String, _ canPick: Bool) -> Color {
        if state == "signed" { return DS.green }
        if state == "today" { return accent }
        return canPick ? DS.text : DS.muted
    }

    private func borderColor(_ state: String) -> Color {
        if state == "signed" { return DS.green.opacity(0.6) }
        if state == "today" { return accent }
        return DS.card
    }

    private func load() {
        Task {
            do {
                let r = try await APIClient.shared.get("/api/signin/calendar?year=\(year)&month=\(month)")
                guard (r["ok"] as? Bool) == true, let data = r["data"] as? [String: Any] else {
                    self.msg = "服务器没接上签到插件"
                    return
                }
                let list = (data["days"] as? [[String: Any]]) ?? []
                let fw = (data["first_weekday"] as? Int) ?? 0
                let c = (data["cards"] as? Int) ?? 0
                let mc = (data["makeup_cost"] as? Int) ?? 1
                let md = (data["makeup_max_days"] as? Int) ?? 0
                self.onMain {
                    self.days = list
                    self.firstWeekday = fw
                    self.cards = c
                    self.cost = mc
                    self.maxDays = md
                }
            } catch {
                self.msg = NetMsg.zh(error)
            }
        }
    }

    private func submit() {
        guard !selected.isEmpty else { return }
        busy = true
        let date = selected
        Task {
            do {
                let r = try await APIClient.shared.post("/api/signin/makeup", ["date": date])
                let ok = (r["ok"] as? Bool) ?? false
                let text = (r["message"] as? String) ?? (ok ? "补签成功" : "补签失败")
                self.onMain {
                    self.busy = false
                    self.msg = ok ? "" : text
                    self.selected = ""
                }
                store.toast(text)
                if ok {
                    await store.loadCheckIn()
                    await store.loadMe()
                }
                load()
            } catch {
                self.onMain { self.busy = false }
                self.msg = NetMsg.zh(error)
            }
        }
    }

    private func onMain(_ block: @escaping () -> Void) {
        DispatchQueue.main.async(execute: block)
    }
}
