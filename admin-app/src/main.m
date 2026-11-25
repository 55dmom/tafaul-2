// «لوحة تفاؤل» — a single full-screen WKWebView around https://tafaul-api.sites.tab.bot/admin/
#import <UIKit/UIKit.h>
#import <WebKit/WebKit.h>

static NSString *const kHost = @"tafaul-api.sites.tab.bot";
static NSString *const kStart = @"https://tafaul-api.sites.tab.bot/admin/";

@interface PanelVC : UIViewController <WKNavigationDelegate, WKUIDelegate>
@property (nonatomic, strong) WKWebView *web;
@property (nonatomic, strong) UIView *offline;
@property (nonatomic, strong) UIActivityIndicatorView *spinner;
@property (nonatomic, assign) BOOL loadedOnce;
@end

@implementation PanelVC

static UIColor *BG(void) { return [UIColor colorWithRed:0xF4/255.0 green:0xF7/255.0 blue:0xFC/255.0 alpha:1]; }
static UIColor *BLUE(void) { return [UIColor colorWithRed:55/255.0 green:141/255.0 blue:247/255.0 alpha:1]; }

- (UIStatusBarStyle)preferredStatusBarStyle {
    if (@available(iOS 13.0, *)) return UIStatusBarStyleDarkContent;
    return UIStatusBarStyleDefault;
}

- (void)viewDidLoad {
    [super viewDidLoad];
    self.view.backgroundColor = BG();
    self.view.semanticContentAttribute = UISemanticContentAttributeForceRightToLeft;

    WKWebViewConfiguration *cfg = [WKWebViewConfiguration new];
    cfg.websiteDataStore = [WKWebsiteDataStore defaultDataStore];   // persistent cookies + localStorage
    cfg.allowsInlineMediaPlayback = YES;
    cfg.applicationNameForUserAgent = @"Mobile/15E148 TafaulAdmin/1.0";
    cfg.preferences.javaScriptCanOpenWindowsAutomatically = NO;

    WKWebView *w = [[WKWebView alloc] initWithFrame:self.view.bounds configuration:cfg];
    w.translatesAutoresizingMaskIntoConstraints = NO;
    w.navigationDelegate = self;
    w.UIDelegate = self;
    w.opaque = NO;
    w.backgroundColor = BG();
    w.scrollView.backgroundColor = BG();
    // the panel uses viewport-fit=cover + env(safe-area-inset-*) itself
    w.scrollView.contentInsetAdjustmentBehavior = UIScrollViewContentInsetAdjustmentNever;
    w.scrollView.alwaysBounceVertical = YES;
    w.allowsBackForwardNavigationGestures = YES;
    w.allowsLinkPreview = NO;
    [self.view addSubview:w];
    [NSLayoutConstraint activateConstraints:@[
        [w.topAnchor constraintEqualToAnchor:self.view.topAnchor],
        [w.bottomAnchor constraintEqualToAnchor:self.view.bottomAnchor],
        [w.leadingAnchor constraintEqualToAnchor:self.view.leadingAnchor],
        [w.trailingAnchor constraintEqualToAnchor:self.view.trailingAnchor]]];
    self.web = w;

    UIRefreshControl *rc = [UIRefreshControl new];
    rc.tintColor = BLUE();
    [rc addTarget:self action:@selector(pulled:) forControlEvents:UIControlEventValueChanged];
    w.scrollView.refreshControl = rc;

    UIActivityIndicatorView *sp = [[UIActivityIndicatorView alloc] initWithActivityIndicatorStyle:UIActivityIndicatorViewStyleLarge];
    sp.color = BLUE();
    sp.translatesAutoresizingMaskIntoConstraints = NO;
    sp.hidesWhenStopped = YES;
    [self.view addSubview:sp];
    [NSLayoutConstraint activateConstraints:@[
        [sp.centerXAnchor constraintEqualToAnchor:self.view.centerXAnchor],
        [sp.centerYAnchor constraintEqualToAnchor:self.view.centerYAnchor]]];
    self.spinner = sp;

    [self buildOffline];
    [self loadStart];
}

- (void)loadStart {
    self.offline.hidden = YES;
    if (!self.loadedOnce) [self.spinner startAnimating];
    NSURLRequest *r = [NSURLRequest requestWithURL:[NSURL URLWithString:kStart]
                                       cachePolicy:NSURLRequestUseProtocolCachePolicy timeoutInterval:30];
    [self.web loadRequest:r];
}

- (void)pulled:(UIRefreshControl *)rc {
    if (self.web.URL && self.offline.hidden) [self.web reload];
    else [self loadStart];
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(8 * NSEC_PER_SEC)), dispatch_get_main_queue(), ^{ [rc endRefreshing]; });
}

- (void)retry { [self loadStart]; }

- (void)buildOffline {
    UIView *v = [UIView new];
    v.translatesAutoresizingMaskIntoConstraints = NO;
    v.backgroundColor = BG();
    v.hidden = YES;
    v.semanticContentAttribute = UISemanticContentAttributeForceRightToLeft;
    [self.view addSubview:v];
    [NSLayoutConstraint activateConstraints:@[
        [v.topAnchor constraintEqualToAnchor:self.view.topAnchor],
        [v.bottomAnchor constraintEqualToAnchor:self.view.bottomAnchor],
        [v.leadingAnchor constraintEqualToAnchor:self.view.leadingAnchor],
        [v.trailingAnchor constraintEqualToAnchor:self.view.trailingAnchor]]];

    UIImageView *icon = [UIImageView new];
    if (@available(iOS 13.0, *)) {
        UIImageSymbolConfiguration *sc = [UIImageSymbolConfiguration configurationWithPointSize:54 weight:UIImageSymbolWeightRegular];
        icon.image = [UIImage systemImageNamed:@"wifi.slash" withConfiguration:sc];
    }
    icon.tintColor = BLUE();
    icon.contentMode = UIViewContentModeScaleAspectFit;

    UILabel *t = [UILabel new];
    t.text = @"لا يوجد اتصال بالإنترنت";
    t.font = [UIFont systemFontOfSize:21 weight:UIFontWeightBold];
    t.textColor = [UIColor colorWithRed:0.10 green:0.16 blue:0.27 alpha:1];
    t.textAlignment = NSTextAlignmentCenter;
    t.numberOfLines = 0;

    UILabel *s = [UILabel new];
    s.text = @"تأكّد من اتصالك بالإنترنت ثم اضغط «إعادة المحاولة»";
    s.font = [UIFont systemFontOfSize:16];
    s.textColor = [UIColor colorWithRed:0.38 green:0.44 blue:0.53 alpha:1];
    s.textAlignment = NSTextAlignmentCenter;
    s.numberOfLines = 0;

    UIButton *b = [UIButton buttonWithType:UIButtonTypeSystem];
    [b setTitle:@"إعادة المحاولة" forState:UIControlStateNormal];
    [b setTitleColor:UIColor.whiteColor forState:UIControlStateNormal];
    b.titleLabel.font = [UIFont systemFontOfSize:18 weight:UIFontWeightBold];
    b.backgroundColor = BLUE();
    b.layer.cornerRadius = 14;
    b.contentEdgeInsets = UIEdgeInsetsMake(13, 34, 13, 34);
    [b addTarget:self action:@selector(retry) forControlEvents:UIControlEventTouchUpInside];

    UIStackView *st = [[UIStackView alloc] initWithArrangedSubviews:@[icon, t, s, b]];
    st.axis = UILayoutConstraintAxisVertical;
    st.alignment = UIStackViewAlignmentCenter;
    st.spacing = 16;
    [st setCustomSpacing:28 afterView:s];
    st.translatesAutoresizingMaskIntoConstraints = NO;
    [v addSubview:st];
    [NSLayoutConstraint activateConstraints:@[
        [st.centerXAnchor constraintEqualToAnchor:v.centerXAnchor],
        [st.centerYAnchor constraintEqualToAnchor:v.centerYAnchor],
        [st.leadingAnchor constraintGreaterThanOrEqualToAnchor:v.layoutMarginsGuide.leadingAnchor],
        [st.trailingAnchor constraintLessThanOrEqualToAnchor:v.layoutMarginsGuide.trailingAnchor]]];
    self.offline = v;
}

#pragma mark navigation

static BOOL IsOurs(NSURL *u) {
    NSString *sch = u.scheme.lowercaseString;
    if ([sch isEqualToString:@"about"] || [sch isEqualToString:@"blob"] || [sch isEqualToString:@"data"]) return YES;
    if (![sch isEqualToString:@"https"] && ![sch isEqualToString:@"http"]) return NO;
    return [u.host.lowercaseString isEqualToString:kHost];
}

- (void)openOutside:(NSURL *)u {
    if (!u) return;
    [[UIApplication sharedApplication] openURL:u options:@{} completionHandler:nil];
}

- (void)webView:(WKWebView *)webView decidePolicyForNavigationAction:(WKNavigationAction *)a
decisionHandler:(void (^)(WKNavigationActionPolicy))decisionHandler {
    NSURL *u = a.request.URL;
    if (u && !IsOurs(u)) {
        if (a.targetFrame == nil || a.targetFrame.isMainFrame || a.navigationType == WKNavigationTypeLinkActivated) {
            [self openOutside:u];
            decisionHandler(WKNavigationActionPolicyCancel);
            return;
        }
    }
    decisionHandler(WKNavigationActionPolicyAllow);
}

// target=_blank / window.open
- (WKWebView *)webView:(WKWebView *)webView createWebViewWithConfiguration:(WKWebViewConfiguration *)c
   forNavigationAction:(WKNavigationAction *)a windowFeatures:(WKWindowFeatures *)f {
    NSURL *u = a.request.URL;
    if (u) {
        if (IsOurs(u)) [webView loadRequest:a.request];
        else [self openOutside:u];
    }
    return nil;
}

- (void)webView:(WKWebView *)webView didFinishNavigation:(WKNavigation *)n {
    self.loadedOnce = YES;
    self.offline.hidden = YES;
    [self.spinner stopAnimating];
    [self.web.scrollView.refreshControl endRefreshing];
}

- (void)failed:(NSError *)e {
    [self.spinner stopAnimating];
    [self.web.scrollView.refreshControl endRefreshing];
    if ([e.domain isEqualToString:NSURLErrorDomain] && e.code == NSURLErrorCancelled) return;
    if ([e.domain isEqualToString:@"WebKitErrorDomain"] && e.code == 102) return;   // frame load interrupted (handled externally)
    if ([e.domain isEqualToString:NSURLErrorDomain]) self.offline.hidden = NO;
}
- (void)webView:(WKWebView *)webView didFailProvisionalNavigation:(WKNavigation *)n withError:(NSError *)e { [self failed:e]; }
- (void)webView:(WKWebView *)webView didFailNavigation:(WKNavigation *)n withError:(NSError *)e { [self failed:e]; }
- (void)webViewWebContentProcessDidTerminate:(WKWebView *)webView { [webView reload]; }

#pragma mark JS dialogs (the panel uses confirm() before deletes)

- (UIViewController *)top {
    UIViewController *v = self;
    while (v.presentedViewController) v = v.presentedViewController;
    return v;
}
- (void)webView:(WKWebView *)webView runJavaScriptAlertPanelWithMessage:(NSString *)m initiatedByFrame:(WKFrameInfo *)f
completionHandler:(void (^)(void))done {
    UIAlertController *ac = [UIAlertController alertControllerWithTitle:nil message:m preferredStyle:UIAlertControllerStyleAlert];
    [ac addAction:[UIAlertAction actionWithTitle:@"حسناً" style:UIAlertActionStyleDefault handler:^(UIAlertAction *x){ done(); }]];
    [[self top] presentViewController:ac animated:YES completion:nil];
}
- (void)webView:(WKWebView *)webView runJavaScriptConfirmPanelWithMessage:(NSString *)m initiatedByFrame:(WKFrameInfo *)f
completionHandler:(void (^)(BOOL))done {
    UIAlertController *ac = [UIAlertController alertControllerWithTitle:nil message:m preferredStyle:UIAlertControllerStyleAlert];
    [ac addAction:[UIAlertAction actionWithTitle:@"إلغاء" style:UIAlertActionStyleCancel handler:^(UIAlertAction *x){ done(NO); }]];
    [ac addAction:[UIAlertAction actionWithTitle:@"تأكيد" style:UIAlertActionStyleDefault handler:^(UIAlertAction *x){ done(YES); }]];
    [[self top] presentViewController:ac animated:YES completion:nil];
}
- (void)webView:(WKWebView *)webView runJavaScriptTextInputPanelWithPrompt:(NSString *)p defaultText:(NSString *)d
initiatedByFrame:(WKFrameInfo *)f completionHandler:(void (^)(NSString *))done {
    UIAlertController *ac = [UIAlertController alertControllerWithTitle:nil message:p preferredStyle:UIAlertControllerStyleAlert];
    [ac addTextFieldWithConfigurationHandler:^(UITextField *tf){ tf.text = d; tf.textAlignment = NSTextAlignmentRight; }];
    __weak UIAlertController *wac = ac;
    [ac addAction:[UIAlertAction actionWithTitle:@"إلغاء" style:UIAlertActionStyleCancel handler:^(UIAlertAction *x){ done(nil); }]];
    [ac addAction:[UIAlertAction actionWithTitle:@"تم" style:UIAlertActionStyleDefault handler:^(UIAlertAction *x){ done(wac.textFields.firstObject.text ?: @""); }]];
    [[self top] presentViewController:ac animated:YES completion:nil];
}
@end

@interface AppDelegate : UIResponder <UIApplicationDelegate>
@property (nonatomic, strong) UIWindow *window;
@end
@implementation AppDelegate
- (BOOL)application:(UIApplication *)app didFinishLaunchingWithOptions:(NSDictionary *)opts {
    self.window = [[UIWindow alloc] initWithFrame:UIScreen.mainScreen.bounds];
    if (@available(iOS 13.0, *)) self.window.overrideUserInterfaceStyle = UIUserInterfaceStyleLight;
    self.window.rootViewController = [PanelVC new];
    [self.window makeKeyAndVisible];
    return YES;
}
@end

int main(int argc, char *argv[]) {
    @autoreleasepool {
        return UIApplicationMain(argc, argv, nil, NSStringFromClass([AppDelegate class]));
    }
}
