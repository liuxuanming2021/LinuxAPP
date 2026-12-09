import SwiftUI

/// 社交页右上角「在线玩家」整页：名字、等级、所在世界，按名字排序。
/// iOS 13 兼容：不用 List(selection:) / LazyVStack 的 iOS 14 特性，ScrollView + VStack。
struct OnlineSheet: View {
    @EnvironmentObject var store: AppState
    @Environment(\.presentationMode) private var presented
    @State private var busy = false

    private var sorted: [OnlinePlayer] {
        store.online.sorted {
            $0.id.lowercased() < $1.id.lowercased()
        }
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                Text("在线玩家").font(.system(size: 17, weight: .bold))
                    .foregroundColor(DS.text)
                Text("\(store.online.count)")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 2)
                    .background(store.accent.color)
                    .clipShape(Capsule())
                Spacer()
                Button(action: { reload() }) {
                    Image(systemName: busy ? "arrow.triangle.2.circlepath" : "arrow.clockwise")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(store.accent.color)
                }
                Button(action: { presented.wrappedValue.dismiss() }) {
                    Image(systemName: "xmark")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(DS.muted)
                }
                .padding(.leading, 4)
            }
            .padding(.horizontal, 18)
            .padding(.top, 16)
            .padding(.bottom, 10)

            Divider()

            if sorted.isEmpty {
                VStack(spacing: 8) {
                    Image(systemName: "person.2.slash")
                        .font(.system(size: 26))
                        .foregroundColor(DS.muted)
                    Text("现在没有玩家在线")
                        .font(.system(size: 14))
                        .foregroundColor(DS.muted)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                ScrollView(.vertical, showsIndicators: false) {
                    VStack(spacing: 0) {
                        ForEach(sorted) { p in
                            row(p)
                            Divider().padding(.leading, 58)
                        }
                    }
                    .padding(.bottom, 20)
                }
            }
        }
        .background(DS.bg.edgesIgnoringSafeArea(.all))
        .onAppear {
            Task { await store.loadOnline() }
        }
    }

    private func row(_ p: OnlinePlayer) -> some View {
        HStack(spacing: 12) {
            Text(String(p.id.prefix(1)).uppercased())
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(DS.text)
                .frame(width: 34, height: 34)
                .background(DS.chip)
                .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))

            VStack(alignment: .leading, spacing: 2) {
                Text(p.id)
                    .font(.system(size: 14.5, weight: .semibold))
                    .foregroundColor(DS.text)
                    .lineLimit(1)
                Text(meta(p))
                    .font(.system(size: 11.5))
                    .foregroundColor(DS.muted)
                    .lineLimit(1)
            }
            Spacer()
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 9)
    }

    private func meta(_ p: OnlinePlayer) -> String {
        var bits: [String] = []
        if p.level > 0 { bits.append("Lv \(p.level)") }
        if !p.world.isEmpty { bits.append(p.world) }
        return bits.isEmpty ? "在线" : bits.joined(separator: " · ")
    }

    private func reload() {
        if busy { return }
        busy = true
        Task {
            await store.loadOnline()
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.6) { busy = false }
        }
    }
}
