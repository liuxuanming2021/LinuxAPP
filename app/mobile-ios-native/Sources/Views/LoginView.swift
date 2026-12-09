import SwiftUI
import UIKit

struct LoginView: View {
    @EnvironmentObject var store: AppState
    @State private var name = ""
    @State private var password = ""
    @State private var diag = ""
    /// 是否已勾选《用户协议》：未勾选不允许点登录
    @State private var agreed = false

    var body: some View {
        ZStack {
            DS.bg.edgesIgnoringSafeArea(.all)

            ScrollView {
                VStack(spacing: 18) {
                    Spacer().frame(height: 40)

                    ZStack {
                        RoundedRectangle(cornerRadius: 20, style: .continuous)
                            .fill(Color.white)
                        Image("AppMark")
                            .resizable()
                            .scaledToFit()
                            .frame(width: 66, height: 66)
                    }
                    .frame(width: 84, height: 84)
                    .shadow(color: Color.black.opacity(0.15), radius: 14, y: 8)

                    VStack(spacing: 4) {
                        Text("LinuxAPP").font(.system(size: 26, weight: .bold))
                        Text("服务器数据 · 手机版").font(.system(size: 13)).foregroundColor(DS.muted)
                    }

                    VStack(spacing: 10) {
                        LabeledField(title: "服务器接口", text: $store.serverText, placeholder: "https://服务器IP:49283")
                        LabeledField(title: "游戏 ID", text: $name, placeholder: "你在服务器里的名字")
                        LabeledField(title: "密码", text: $password, placeholder: "进游戏用的那个密码", secure: true)
                    }

                    // 用户协议：必须勾选，点文字用系统浏览器打开官网协议页
                    HStack(alignment: .top, spacing: 8) {
                        Button {
                            agreed.toggle()
                        } label: {
                            Image(systemName: agreed ? "checkmark.square.fill" : "square")
                                .font(.system(size: 19))
                                .foregroundColor(agreed ? store.accent.color : DS.muted)
                        }
                        .buttonStyle(.plain)

                        HStack(spacing: 2) {
                            Text("我已阅读并同意")
                                .font(.system(size: 13))
                                .foregroundColor(DS.text2)
                            // 部署目标是 iOS 13，Link 要 14+，这里用 UIApplication.open 保证老系统也能跳
                            Button {
                                if let url = URL(string: "https://nalxer.top/terms.html") {
                                    UIApplication.shared.open(url)
                                }
                            } label: {
                                Text("《用户协议》")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(store.accent.color)
                            }
                            .buttonStyle(.plain)
                        }
                        .padding(.top, 1)

                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 2)

                    Button {
                        guard agreed else { return }
                        Task { store.login(name: name, password: password) { _ in } }
                    } label: {
                        Text(store.busy ? "登录中…" : "登录")
                            .font(.system(size: 16, weight: .semibold))
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(store.accent.color)
                            .foregroundColor(.white)
                            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                    }
                    .disabled(!agreed || store.busy)
                    .opacity(agreed ? 1.0 : 0.55)

                    Button {
                        Task { await testConnection() }
                    } label: {
                        Text("测试连接").frame(maxWidth: .infinity).padding(.vertical, 12)
                    }
                    .background(DS.card)
                    .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))

                    if !store.upgradeNotice.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("需要升级 App").font(.system(size: 14, weight: .semibold)).foregroundColor(.orange)
                            Text(store.upgradeNotice).font(.system(size: 12)).foregroundColor(DS.text2)
                            Button {
                                if let u = URL(string: "https://nalxer.top/download.html") { UIApplication.shared.open(u) }
                            } label: {
                                Text("去官网下载最新版").frame(maxWidth: .infinity).padding(.vertical, 10)
                            }
                            .background(Color.orange.opacity(0.16))
                            .foregroundColor(.orange)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        }
                        .padding(12)
                        .background(Color.orange.opacity(0.08))
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    if let e = store.errorText {
                        Text(e).font(.system(size: 13)).foregroundColor(.red)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if !diag.isEmpty {
                        Text(diag).font(.system(size: 12)).foregroundColor(DS.text2)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }

                    Text("用游戏里的 ID 和密码登录，和进服时是同一个密码。")
                        .font(.system(size: 12)).foregroundColor(DS.muted)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding(20)
            }
        }
    }

    private func testConnection() async {
        store.applyServer()
        guard let base = APIClient.shared.base else { diag = "地址不对"; return }
        do {
            let (data, _) = try await HTTP.get(base.appendingPathComponent("api/health"))
            if let obj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                let v = (obj["version"] as? String) ?? "?"
                diag = "连接成功：HTTP 200，服务端版本 \(v)"
            } else { diag = "连上了，但返回的不是 JSON" }
        } catch {
            diag = "连不上：\(NetMsg.zh(error))"
        }
    }
}

struct LabeledField: View {
    let title: String
    @Binding var text: String
    var placeholder: String = ""
    var secure = false

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title).font(.system(size: 13)).foregroundColor(DS.muted)
            Group {
                if secure { SecureField(placeholder, text: $text) }
                else { TextField(placeholder, text: $text) }
            }
            .autocapitalization(.none)
            .disableAutocorrection(true)
            .padding(.horizontal, 14).padding(.vertical, 13)
            .background(DS.card)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
    }
}
