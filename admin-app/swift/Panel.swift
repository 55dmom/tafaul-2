
// «لوحة تفاؤل» — one full-screen WKWebView around https://tafaul-api.sites.tab.bot/admin/
// v1.0 (2): Swift + UIScene lifecycle (required on iOS 27 for apps built with the 27 SDK), same recipe as the main app.
import UIKit
import WebKit

let kHost = "tafaul-api.sites.tab.bot"
let kStart = URL(string: "https://tafaul-api.sites.tab.bot/admin/")!
let kBG = UIColor(red: 0xF4/255.0, green: 0xF7/255.0, blue: 0xFC/255.0, alpha: 1)
let kBlue = UIColor(red: 55/255.0, green: 141/255.0, blue: 247/255.0, alpha: 1)

func act(_ cs: [AnyObject]) { for c in cs { c.setValue(true, forKey: "active") } }

final class PanelVC: UIViewController, WKNavigationDelegate, WKUIDelegate {
    var web: WKWebView!
    let offline = UIView()
    let spinner = UIActivityIndicatorView(style: .large)
    var loadedOnce = false

    override var preferredStatusBarStyle: UIStatusBarStyle { .darkContent }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = kBG
        view.semanticContentAttribute = .forceRightToLeft
        let cfg = WKWebViewConfiguration()
        cfg.websiteDataStore = WKWebsiteDataStore.default()
        cfg.allowsInlineMediaPlayback = true
        cfg.applicationNameForUserAgent = "Mobile/15E148 TafaulAdmin/1.0"
        cfg.preferences.javaScriptCanOpenWindowsAutomatically = false
        let w = WKWebView(frame: view.bounds, configuration: cfg)
        w.translatesAutoresizingMaskIntoConstraints = false
        w.navigationDelegate = self
        w.uiDelegate = self
        w.isOpaque = false
        w.backgroundColor = kBG
        w.scrollView.backgroundColor = kBG
        w.scrollView.contentInsetAdjustmentBehavior = .never   // the panel handles env(safe-area-inset-*) itself
        w.scrollView.alwaysBounceVertical = true
        w.allowsBackForwardNavigationGestures = true
        w.allowsLinkPreview = false
        view.addSubview(w)
        pin(w)
        web = w

        let rc = UIRefreshControl()
        rc.tintColor = kBlue
        rc.addTarget(self, action: #selector(pulled(_:)), for: .valueChanged)
        w.scrollView.refreshControl = rc

        spinner.color = kBlue
        spinner.hidesWhenStopped = true
        spinner.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(spinner)
        act([spinner.centerXAnchor.constraint(equalTo: view.centerXAnchor),
                                     spinner.centerYAnchor.constraint(equalTo: view.centerYAnchor)])
        buildOffline()
        loadStart()
    }

    func pin(_ v: UIView) {
        act([v.topAnchor.constraint(equalTo: view.topAnchor),
                                     v.bottomAnchor.constraint(equalTo: view.bottomAnchor),
                                     v.leadingAnchor.constraint(equalTo: view.leadingAnchor),
                                     v.trailingAnchor.constraint(equalTo: view.trailingAnchor)])
    }

    func loadStart() {
        offline.isHidden = true
        if !loadedOnce { spinner.startAnimating() }
        web.load(URLRequest(url: kStart, cachePolicy: .useProtocolCachePolicy, timeoutInterval: 30))
    }

    @objc func pulled(_ rc: UIRefreshControl) {
        if web.url != nil && offline.isHidden { web.reload() } else { loadStart() }
        DispatchQueue.main.asyncAfter(deadline: .now() + 8) { rc.endRefreshing() }
    }

    @objc func retry() { loadStart() }

    func buildOffline() {
        offline.translatesAutoresizingMaskIntoConstraints = false
        offline.backgroundColor = kBG
        offline.isHidden = true
        offline.semanticContentAttribute = .forceRightToLeft
        view.addSubview(offline)
        pin(offline)
        let icon = UIImageView(image: UIImage(systemName: "wifi.slash", withConfiguration: UIImage.SymbolConfiguration(pointSize: 54, weight: .regular)))
        icon.tintColor = kBlue
        icon.contentMode = .scaleAspectFit
        let t = UILabel()
        t.text = "لا يوجد اتصال بالإنترنت"
        t.font = .systemFont(ofSize: 21, weight: .bold)
        t.textColor = UIColor(red: 0.10, green: 0.16, blue: 0.27, alpha: 1)
        t.textAlignment = .center
        t.numberOfLines = 0
        let s = UILabel()
        s.text = "تأكّد من اتصالك بالإنترنت ثم اضغط «إعادة المحاولة»"
        s.font = .systemFont(ofSize: 16)
        s.textColor = UIColor(red: 0.38, green: 0.44, blue: 0.53, alpha: 1)
        s.textAlignment = .center
        s.numberOfLines = 0
        let b = UIButton(type: .system)
        b.setTitle("إعادة المحاولة", for: .normal)
        b.setTitleColor(.white, for: .normal)
        b.titleLabel?.font = .systemFont(ofSize: 18, weight: .bold)
        b.backgroundColor = kBlue
        b.layer.cornerRadius = 14
        b.widthAnchor.constraint(greaterThanOrEqualToConstant: 200).isActive = true
        b.heightAnchor.constraint(equalToConstant: 50).isActive = true
        b.addTarget(self, action: #selector(retry), for: .touchUpInside)
        let st = UIStackView(arrangedSubviews: [icon, t, s, b])
        st.axis = .vertical
        st.alignment = .center
        st.spacing = 16
        st.setCustomSpacing(28, after: s)
        st.translatesAutoresizingMaskIntoConstraints = false
        offline.addSubview(st)
        act([st.centerXAnchor.constraint(equalTo: offline.centerXAnchor),
                                     st.centerYAnchor.constraint(equalTo: offline.centerYAnchor),
                                     st.leadingAnchor.constraint(greaterThanOrEqualTo: offline.layoutMarginsGuide.leadingAnchor),
                                     st.trailingAnchor.constraint(lessThanOrEqualTo: offline.layoutMarginsGuide.trailingAnchor)])
    }

    // navigation
    func isOurs(_ u: URL) -> Bool {
        let sch = (u.scheme ?? "").lowercased()
        if sch == "about" || sch == "blob" || sch == "data" { return true }
        if sch != "https" && sch != "http" { return false }
        return (u.host ?? "").lowercased() == kHost
    }
    func openOutside(_ u: URL) { UIApplication.shared.open(u, options: [:], completionHandler: nil) }

    func webView(_ webView: WKWebView, decidePolicyFor a: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        if let u = a.request.url, !isOurs(u) {
            if a.targetFrame == nil || a.targetFrame!.isMainFrame || a.navigationType == .linkActivated {
                openOutside(u); decisionHandler(.cancel); return
            }
        }
        decisionHandler(.allow)
    }
    func webView(_ webView: WKWebView, createWebViewWith c: WKWebViewConfiguration, for a: WKNavigationAction, windowFeatures f: WKWindowFeatures) -> WKWebView? {
        if let u = a.request.url { if isOurs(u) { webView.load(a.request) } else { openOutside(u) } }
        return nil
    }
    func webView(_ webView: WKWebView, didFinish n: WKNavigation!) {
        loadedOnce = true
        offline.isHidden = true
        spinner.stopAnimating()
        web.scrollView.refreshControl?.endRefreshing()
    }
    func failed(_ e: Error) {
        spinner.stopAnimating()
        web.scrollView.refreshControl?.endRefreshing()
        let ns = e as NSError
        if ns.domain == "NSURLErrorDomain" && ns.code == -999 { return }
        if ns.domain == "WebKitErrorDomain" && ns.code == 102 { return }
        if ns.domain == "NSURLErrorDomain" { offline.isHidden = false }
    }
    func webView(_ webView: WKWebView, didFailProvisionalNavigation n: WKNavigation!, withError e: Error) { failed(e) }
    func webView(_ webView: WKWebView, didFail n: WKNavigation!, withError e: Error) { failed(e) }
    func webViewWebContentProcessDidTerminate(_ webView: WKWebView) { webView.reload() }

    // JS dialogs (the panel uses confirm() before deletes)
    func top() -> UIViewController { var v: UIViewController = self; while let p = v.presentedViewController { v = p }; return v }
    func webView(_ webView: WKWebView, runJavaScriptAlertPanelWithMessage m: String, initiatedByFrame f: WKFrameInfo, completionHandler done: @escaping () -> Void) {
        let ac = UIAlertController(title: nil, message: m, preferredStyle: .alert)
        ac.addAction(UIAlertAction(title: "حسناً", style: .default) { _ in done() })
        top().present(ac, animated: true)
    }
    func webView(_ webView: WKWebView, runJavaScriptConfirmPanelWithMessage m: String, initiatedByFrame f: WKFrameInfo, completionHandler done: @escaping (Bool) -> Void) {
        let ac = UIAlertController(title: nil, message: m, preferredStyle: .alert)
        ac.addAction(UIAlertAction(title: "إلغاء", style: .cancel) { _ in done(false) })
        ac.addAction(UIAlertAction(title: "تأكيد", style: .default) { _ in done(true) })
        top().present(ac, animated: true)
    }
    func webView(_ webView: WKWebView, runJavaScriptTextInputPanelWithPrompt p: String, defaultText d: String?, initiatedByFrame f: WKFrameInfo, completionHandler done: @escaping (String?) -> Void) {
        let ac = UIAlertController(title: nil, message: p, preferredStyle: .alert)
        ac.addTextField { tf in tf.text = d; tf.textAlignment = .right }
        ac.addAction(UIAlertAction(title: "إلغاء", style: .cancel) { _ in done(nil) })
        ac.addAction(UIAlertAction(title: "تم", style: .default) { [weak ac] _ in done(ac?.textFields?.first?.text ?? "") })
        top().present(ac, animated: true)
    }
}

@objc(SceneDelegate)
final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?
    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        guard let ws = scene as? UIWindowScene else { return }
        let w = UIWindow(windowScene: ws)
        w.overrideUserInterfaceStyle = .light
        w.rootViewController = PanelVC()
        w.makeKeyAndVisible()
        window = w
    }
}

@objc(AppDelegate)
final class AppDelegate: UIResponder, UIApplicationDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?) -> Bool { true }
    func application(_ application: UIApplication, configurationForConnecting s: UISceneSession, options: UIScene.ConnectionOptions) -> UISceneConfiguration {
        let c = UISceneConfiguration(name: "Default Configuration", sessionRole: s.role)
        c.delegateClass = SceneDelegate.self
        return c
    }
}
