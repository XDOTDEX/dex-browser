package com.xdotdex.dexbrowser;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.http.SslError;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.lang.ref.WeakReference;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.util.*;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private static final String HOME = "dex://home";
    // Keep in sync with versionName in app/build.gradle and the GitHub
    // release tag (e.g. versionName "1.0" <-> APP_VERSION "v1.0").
    private static final String APP_VERSION = "v2.0.9";
    // Frog-drive looping animation for the homepage logo area. Hosted
    // externally (low-quality 240px, ~195 KB) and streamed/looped by the
    // homepage <video> element, so it is NOT embedded in the APK and the
    // app size stays small. The embedded logo image underneath is the
    // offline / load-failure fallback.
    private static final String FROG_VIDEO_URL =
        "https://dexterbots.eu.cc/files/frog-drive.mp4";
    private static final String UPDATE_API =
        "https://api.github.com/repos/XDOTDEX/dex-browser/releases/latest";
    // Non-API fallback: github.com redirects /releases/latest to the tag
    // page. The unauthenticated API is rate-limited per IP (60/hour), which
    // shared/CGNAT mobile IPs exhaust easily -- that made manual checks
    // fail with "no connection" while the network was fine.
    private static final String UPDATE_LATEST_PAGE =
        "https://github.com/XDOTDEX/dex-browser/releases/latest";
    private static final String UPDATE_APK_URL =
        "https://dexterbots.eu.cc/files/DexBrowser.apk";
    // Google News crypto-founder search RSS for the homepage news feed
    // (US edition, BD edition as JS fallback; trusted sources only in JS). The feed sends no CORS header, so the
    // homepage JS fetch is intercepted in shouldInterceptRequest and the
    // XML is re-served by the app with Access-Control-Allow-Origin.
    private static final String NEWS_RSS_PREFIX = "https://news.google.com/rss";
    private static final String DONATE_BINANCE_UID = "953921117";
    private static final String DONATE_EVM = "0x473377E404057014c9B70DeDd743ec7188354519";
    private static final String DONATE_SOLANA = "7svB3Cb6YVja5ZAAbeMF9J9RMDmNruApRxQvZ9jjTeFJ";

    // Custom wallet bridge (NOT Chrome extensions): the six wallets live
    // in ONE global/default place. Every profile uses the same main
    // bridge and the same remembered default wallet -- no per-profile
    // separation. Opening a wallet hands the current dApp URL to that
    // wallet app (official deep link) so connect/sign/payment happen
    // inside the wallet's own browser, where they work properly.
    // {id, name, chains, android package, official download/web page}
    private static final String[][] WALLETS = {
        {"binance", "Binance Wallet", "BNB Chain \u00b7 EVM \u00b7 Solana \u00b7 TON",
         "com.binance.dev", "https://www.binance.com/en/download"},
        {"metamask", "MetaMask", "Ethereum \u00b7 BNB Chain \u00b7 EVM",
         "io.metamask", "https://metamask.io/download/"},
        {"keeper", "Keeper (Tonkeeper)", "TON \u00b7 EVM \u00b7 Solana",
         "com.ton_keeper", "https://keeperwallet.com/"},
        {"okx", "OKX Wallet", "EVM \u00b7 Solana \u00b7 TON \u00b7 BTC",
         "com.okinc.okex.gp", "https://www.okx.com/download"},
        {"bitget", "Bitget Wallet", "EVM \u00b7 Solana \u00b7 TON \u00b7 TRON",
         "com.bitkeep.wallet", "https://web3.bitget.com/en/wallet-download"},
        {"phantom", "Phantom", "Solana \u00b7 Ethereum \u00b7 EVM",
         "app.phantom", "https://phantom.app/download"},
    };
    // Provider shim injected at document start (and re-injected on page
    // start/finish) so dApps detect a wallet provider early instead of
    // "no wallet found". Honest by design: it never fakes an account or
    // signature. Connect/sign requests are queued one at a time, open
    // the chosen wallet app with this page, then reject with a clear
    // message because a signature cannot return into this page -- the
    // user finishes inside the wallet browser. Read-only chain info is
    // answered locally (BNB Chain default).
    // Make any site's video playable: native controls + inline playback,
    // even when the site hides controls or blocks inline play.
    private static final String VIDEO_JS =
        "(function(){if(window.__dexVideo)return;window.__dexVideo=1;"
        + "function fix(v){try{if(v.classList&&v.classList.contains('logoVid'))return;"
        + "v.setAttribute('controls','');v.setAttribute('playsinline','');"
        + "v.setAttribute('webkit-playsinline','');v.preload='metadata';}catch(e){}}"
        + "function scan(){document.querySelectorAll('video').forEach(fix);}"
        + "scan();new MutationObserver(scan).observe(document.documentElement,{childList:true,subtree:true});"
        + "setInterval(scan,3000);})();";
    private static final String WALLET_SHIM_JS =
        "(function(){if(window.__dexWallet)return;window.__dexWallet=1;"
        + "var q=Promise.resolve();"
        + "function go(method){q=q.then(function(){return new Promise(function(res,rej){"
        + "try{if(window.DexWalletBridge)DexWalletBridge.request(method,location.href);}catch(e){}"
        + "setTimeout(function(){var e=new Error('DexBrowser opened your wallet app with this dApp. "
        + "Connect/sign there -- a signature cannot return to this page.');e.code=4001;rej(e);},1500);"
        + "});});return q;}"
        + "var listeners={};"
        + "var eth={isDexBrowser:true,isMetaMask:false,chainId:'0x38',networkVersion:'56',selectedAddress:null,"
        + "on:function(ev,cb){(listeners[ev]=listeners[ev]||[]).push(cb);return eth;},"
        + "removeListener:function(ev,cb){var a=listeners[ev]||[];var i=a.indexOf(cb);if(i>=0)a.splice(i,1);return eth;},"
        + "request:function(args){var m=(args&&args.method)||'';"
        + "if(m==='eth_chainId')return Promise.resolve('0x38');"
        + "if(m==='net_version')return Promise.resolve('56');"
        + "if(m==='eth_accounts'||m==='wallet_getPermissions')return Promise.resolve([]);"
        + "if(m==='eth_coinbase')return Promise.resolve(null);"
        + "return go(m);},"
        + "enable:function(){return go('eth_requestAccounts');},"
        + "send:function(m){return eth.request(typeof m==='string'?{method:m}:m);},"
        + "sendAsync:function(p,cb){eth.request(p).then(function(r){cb(null,{id:p.id,jsonrpc:'2.0',result:r});},"
        + "function(e){cb(e);});}};"
        + "if(!window.ethereum)window.ethereum=eth;"
        + "window.okxwallet=window.okxwallet||eth;"
        + "window.bitkeep=window.bitkeep||{ethereum:eth};"
        + "var sol={isDexBrowser:true,isPhantom:false,publicKey:null,isConnected:false,"
        + "on:function(){return sol;},removeListener:function(){return sol;},"
        + "connect:function(){return go('solana_connect');},"
        + "disconnect:function(){return Promise.resolve();},"
        + "signTransaction:function(){return go('solana_signTransaction');},"
        + "signAllTransactions:function(){return go('solana_signAllTransactions');},"
        + "signMessage:function(){return go('solana_signMessage');},"
        + "signAndSendTransaction:function(){return go('solana_signAndSendTransaction');}};"
        + "if(!window.solana)window.solana=sol;"
        + "window.phantom=window.phantom||{solana:sol};"
        + "try{var info={uuid:'dexbrowser-wallet-bridge',name:'DexBrowser Wallet',"
        + "icon:'',rdns:'com.xdotdex.dexbrowser'};"
        + "var announce=function(){window.dispatchEvent(new CustomEvent('eip6963:announceProvider',"
        + "{detail:Object.freeze({info:info,provider:eth})}));};"
        + "window.addEventListener('eip6963:requestProvider',announce);announce();}catch(e){}"
        + "})();";
    private static final int REQ_EXPORT = 1001;
    private static final int REQ_IMPORT = 1002;
    private static final int REQ_NOTIFICATIONS = 1003;
    private static final int REQ_FILE_CHOOSER = 1004;
    private static final int REQ_MEDIA = 1005;
    private static final int REQ_STORAGE = 1006;
    private static final Map<String, List<Bundle>> savedTabStates = new HashMap<>();
    private static final Map<String, Integer> savedTabCurrent = new HashMap<>();
    private String pendingDownloadUrl, pendingDownloadUa, pendingDownloadCd, pendingDownloadMime;
    // Tab that started the download waiting on the storage permission,
    // so a blob: download can still run in its own page afterwards.
    private WeakReference<WebView> pendingDownloadSource;
    private String blobToken, blobName, blobMime;
    private long blobTokenAt;
    // Tab the pending blob token was issued to; the bridge only accepts
    // the token back from that same WebView.
    private WeakReference<WebView> blobSource;
    private static final int BACKUP_VERSION = 1;
    // Channel/app logo (assets/logo.png resized to 160px WebP) for the
    // built-in homepage; embedded so it shows offline with no request.
    private static final String LOGO_DATA_URI =
        "data:image/webp;base64,"
        + "UklGRoAVAABXRUJQVlA4WAoAAAAQAAAAnwAAnwAAQUxQSPMBAAABkFvbtmo3+94rDLkKDcUsuwOugCqQuvmZKPsVGCJmtgtgdirp"
        + "nXP2GPr8h94O/SOCDdu2kayk99+NN1Xd0RepFADjSzcbt+7xzHPvVuPm0jiAUhKGRQEwd2X37RFrw9Hb3StzAMpwkhOwdfiTp5i5"
        + "n/24m/GUn4dbQMqDJxXg6gOSbh6sDeHmJB9cBUoa/KnzD1tngrUjWicenh/woTSGxd2gOWuKG2N3EWOp/07Y/MQw1hgLftpE6rdy"
        + "zttkxZpTkds55z73c5PurD3ubOaU+ttv8oQSOGGzn92US1vLqJJTr+6yr2O3R6WCtpZSKF1rDDut1lI7GOv6t1pjFVoSFddQOt9e"
        + "5r6FUwwe3+ZK7tzusaIcKu6hdPS6WehJmK23Vcr5JY2CML5s+1TBhfZzik5daG3S2LMwTbF4NpYwhhU6ReFcwVjBXlSqUkXrJTP/"
        + "GKoS/DcDXKJRFsZLaD9Wdjj9ka4rzo/Ty8cRuhJxvHwtjMKwuNZoHSs7bNxVl7v31OUe5THyPyP/M/I//8WOvnnR+uaV65uXr89r"
        + "oM8Loc+rIc9LItDros+Lo88rpM/LpM5rJdALps+rJs9LJ8/rp8+LKM8rKc/Lqc9rKs8LK8+rK89LLM/rLM+LLc8rLs/Lrs5rL29d"
        + "AHXrKghel0Leuh4AAFZQOCBmEwAAUEcAnQEqoACgAD5hKI9FpCIjlexWOEAGBLSEOAAVT1/Y/Qz4J/d/yg/bz15/F/m/7r/YP2l/"
        + "efn3dK/6j0O/jv2z/L/2z9wfX3/QeBvxS/r/UF/Fv5J/hf7F+2vtyfK/hX4Duu/43/leoL60fQv81/e/3c/x3pcf4/on4gH8v/rv"
        + "+39du83/A/8b2AP5t/hv+f7KH9B/4v8F/qP3P9qH5x/iv+v/kvgE/k39P/3n97/fL/X//////en7Nv3N9m/9l//WhGqS+urgZd41"
        + "GvGlOnAUiHxShhOfuub4vzRUpeQRRQisY82mV7jz+Gl8Pj55u+uGg4oM9HN8QqfL//cFA+3MzvZPj7XPabv8lbCmr5AYcy907eL0"
        + "yBuq9dRf2xinf8ueGi5BKqDZaj5d+NJvQNwYaus4pPSBFxEMw4kkRKlPJsZYW7/RbtdAxDpW+0Dx27oi3L8nZ+HpnffbDTOw4C6P"
        + "iBXJAOYgXuxY5TSIwu0+7uvb3ilyF6t/dIhamZf/H408vnrBvclo/8rIt2sMdKM/PSa1v/mNb/9s4B05mFj6Z4uj155wu/Fu3qN+"
        + "SLN6vTO8FVeDOEolqWo3RytnKs899unsfnXQr+zP+T9x/prnbpZy2H1FFbzGuwVAonBh0TaT6NpzyOWtYCfZXsbXPHrinUanqTbV"
        + "L14psO6o5Flll07/ByilTdqIBXsiD/QCYwlESvxzPnLuDrTBx+A0aDzYICItlC7hiNS7M1wp3HZr8Kcy7rfVk6iLWZjZNxjpmiVI"
        + "AP73V1/UoVuDlwXfLbIAqJd/7M1eDL+zj8KBqB5/TQ9lGt84pwuv1ebgji+24Mre3EgjVZbTp7kKyLZnIG1l0ctQCzoZcixa36aW"
        + "OLJvUCluyHUbmnL/aVhh2vHzAZF/QDdbohckgYoRUK43wLsXGSOxIoWmZGiD85WikefiZRukP9QchYBchR4tZ535k7BEZLe4VN7i"
        + "zMgqP9/L3Bf29f51oPrj8G3h7VMA8J5t5DR35tmuwPxw86FYpL16PtsoTXbKgM7Nrd2Fiks96eaksKImOouaHB8aw2cRItWTjh20"
        + "lN4nkPCCQUdQUmK4Tvmu+SnP7JK/OM6eUkW/Y15GeF0gPxmmxndG9f7taXYYtNk7Vn4eBtkHUoIKWbrtOFcReAwsdCEotlbxuUO0"
        + "Oh2TxNOpkoJFHtGgEOzmimuyFFUnw0YM7ZuWci98idbe5tDmYhioDDvLoqD7zep16GlkmWftSHf6oNRmuAz8ZtNLmkemXKredZKe"
        + "zNVKAF3QQdq42QPlAfdyiUCk5uDRwRBXJSUe+9uANnkTmpICOKMRkQkxlCogi1UhxojEvwWN0B9zJDawulXAZ2tAEZJQs/SLaB/l"
        + "F1Ii8J3jzcgCVPRkv/raeEqyTwKv0SqA09mWb1kVg3Y008W95aCIE/jC+V85FyicfyCyNE0CtOBH1c4a0YvbccW3Y/tsl0NmNo47"
        + "d/WPE14jfGyiLTgFreTX1og4PmPyfcR4XTn9RhZ2PX2rpb/bbKvDsPfcFCCGO7HWvHZwJVw/SdjEIsZoSvOUEHH+en1l1DdCjcc6"
        + "Wd7Rk6gDmbV0/mnei6lDTNrRRZHDEPNjL/K2zYrarguFGtXW7/DTG+yvBWu11fqWYyKE/N++JwnTXas0E6PG/J+BoDNgf6iarOwA"
        + "s17vxnA2ruXI9+Gj+ZEDC6hFobLJh7dAkxzlaIewIcfMnNWW4WEU1KJX4J55VcxLLq4Fb6YP5KBwlfp4DFhU18a5G0tKt31dAGy9"
        + "LpVQQCoOI5FjaDU87zufr03WYf1FierfUHd/5xzn12ilP51i5L1Q+N/oc5m2exRb1LD1XP74/WIz00AnsyOAoNQGLLRKnY7jV555"
        + "aHpVwQ7la53yqc1nQ8uIEYvUTncYH9/gbaaPF/N7etYcZVkeSAyn7XanMBdv2G69j6bikMqn34JlJbbsFZyuwNC1DMZOq3qhaR+5"
        + "D/pTmIhblZI34ee6Znlx/qX51cJevaT34lwWkSeGPBG5lj1vUv/wihycpB4/uihhJKNA2Bcuxp083jjzKkqU7qO0NwSVJ7e2VgvF"
        + "SQnyhNz33nv5OV/9jtlFTYzS8QqU8rUOp/qPx73mE0jpA8Mnx9xBRu+JEe4Y10bWb+lttXdWgn/ZSeraXG7Fiql9ubaXOU7tGm23"
        + "ad/nxqF/XmtZnPC17K0qzFBobnmY2NULWQYsylMGczLxeEUfXKO7Rpiu7Jd5y3dNbJSbF4/Vh5LEMS/4db+aOFi/TVvLs2nXUL1M"
        + "ZNyLjKPOAY2/SBDSvZwyzoC3NSNnvew7UnRuSU65TXfq4Ib9PcJuCz/Rz6fUflalbMbh4YiOiWUODw/dhZ6YApIy8iRqCiJITCrL"
        + "vdzlDuPfJ8FXCvdPGQnf06HCEqmLkPTznKZOrrBdn4yieEjxlfveFMIrZp+g0mBtYQlByXZhaKjCt5emSSsOck8P+B+Hpj2tTdO+"
        + "DXiwDGFe2SsG0D1od/ESfsDJQACM1y/FMZqpklYn1SpE8MHnj7Zid3Pn/0dU2L2bXv9ewo0gZhRbmUjLNeRZwFya0MMi85msasBe"
        + "rOgcDAw/4g8CS2pU3BOwQbIUJPLjB/Z9QvQbAzWuMgN29SD/YCkrgTfMYUIuXQI1cyRYwDO2X9fFu2l4TelUHQVgfQTKLQIATcfb"
        + "1imEdnDcucIqCzBtO6wp409/9uk8VdmBlVQ5RhUaSvOiUTWRukjSod4WQodA6gj5hWi9LZpJUNpJzYBeRTbQ5PuS/oPxrotzpRS1"
        + "DzTcWs96yCh68i1PWODzDzHFWBnsE1M4v7Acxfp4WVpf24MUlhkegMacf/D2foauB4bNwK+K9P6mOmYop5kiPIDYYM7NqxzuVOqX"
        + "/k/utYdy9PSCQL3YOvf0WIGlMwgX/EKSg03acDZWQPN7pZZlRcFPo6MXWHVKwawBg7pkwxnWXiaHe9o27dffaEo1MAcVScB2UTjs"
        + "ew4WNP0e6bWvHXJxL1+k4DYiXn5bqK8iKWDn0/85eiJCYOBrbZOfBBVKXWgPlLmmbM7UunvyC/bJkH0fbn2/YptCnsDe9vPpLJ53"
        + "I4Lk5uclZk7foabYq6LefRE8pV1I1vyAJpocDZTTK/cdHGjCowIDiAkLUFuaL2CAqWgnnewzUBocY8JbnDC+rNsNIgTgmRleo0dk"
        + "DJHUSEsghOUnzheroir4437lKfOuE54aT4apKx2DCrFpR0y9VBru7C9SEcrtg5hdtM53V3YzcD6F9udRZaCsoe32I3vK7neYJPGr"
        + "gcdw+6MgphzkB+OC0o7KCiP735yW1MUgU8//aMHfr7hgMkJEEvF3X4dADj38G5OLl+GdzPc/xMSaGtIaeSuQRDavxOLoOx0sLTjO"
        + "3ewqN2TXIth0HsPAO8IsiyU/pY32FP4IpW0OXPTeYh4YFKv9KYP5ssTFWBnqSm2Qz7YSD4MFjfPrWTQ0djXuimUeC6Lzg/2t2gxV"
        + "VshRYbHkd5xZzcjlhMvwRFag3BQ+rySbOWAHmqiynSrJPiqVi/PDK/ftZfy5AC8zu6KuvlwhFBVfdMv8bWd+ioIfIZxC5qvsuZPO"
        + "uwaVoA9fQf03zPnLEub9P+GslFspJK9uIhzqp1V1pKEK0+79tS5if+2YG2sZiHAubJGwWMtqLPTm08Lis87Rd2RhYO8MD+23WhrF"
        + "tdynwoqAWEklUFKsMhfQT1fvQXzdSV9d9Eqgvl5V5qpLGo45qVjGUYCcP/QL+Ep1iW76UjxMTQxW0Ewzpgl3uFsg5lJ+OZnRZp2J"
        + "9Ng4g3b3SH3pzK+plo9YFeHFKoRCEG8DvmVuNB2HIaZ1kSg6OHmnXIaYiZQq54XJm4LtcUq3axZiLQnzB5cVw4BlWTxbf7S7u5Ay"
        + "T/3hbrxG8l7R5YdADshxvgg9skMy3gFs5hJwBBXwqkFwkG5xFELGw6QdjkZmFX0SpTMk+n64NKD3i/PWp0REE6Hx81wT8FwqKfxy"
        + "F6HP499za/MRDJ8oqaWokvJ5DcM8EOmHmHKqoAfTW3U1o8r0Jo1364FDzFqlfU6/7LvAWBHcoPQ5soGBi2q5hr4QrlNTEc0/WinB"
        + "+nbhKf24Dw987Zvn7YuzknB2zBaJqRgdT+xalNLctswRoecGLAr4jnJGInTBffeb2x1P3tVRsbZTTyNfZPoTCXRytBuyhUc38XEr"
        + "yUfF3+g3k7nZsgJ1P5SNQe5XWWvSI5KpOZ/hmyiFn31prJaNPdABQZc+4m/Y9cZPX+mtWMTssd9REh624o3wlipq720PyNbi1KEN"
        + "S8X8f/6VGGr7qi4sc1Pieoq6azUYgyYx4DbYQnvsLx3qi4ZOxH5INxXyfqo+mTCBoDvv3GQKVr/cmzHtwUndtQP46Ko6BVvOsoME"
        + "agYPGLBmj3hpmGB8QWLZP/RTT7t+IKSXsRTpYBFuWlG2EMatm4m/p/Pvg9fPzQfGbAqOCcC/BzCWvSFfSxdqI/eNDAcuK/VKRVvS"
        + "w/cW4niL+4/36L664CLIITDCrKYwjyv2xGJy7e4gqOre5Ff2crMP4krIaLew1s2oBp2kjnZosGTG0qgGo7qugdLOgFk2EsWI+lR0"
        + "ignIkAwrBqY7Gd55cu8XNCrJ90CrUuwj8TXv28qWmhXQuiml8v09NSzQx0DFwQi8xOgyDRO/Gt3VdG+we1yaVyXsYIycKb/woGWC"
        + "r5wXXr8x39WU8Nuoldvr40mm6s6Zn0qkXocW4MNbEvSjZtdld3n+Pb4XdEuJTnS4wjWPijG2mrxWpzSdOn64p9/FR/9Iea9eFebg"
        + "EOE2WFeUtgtuLuLT9LHQLENhYooGjY7FdqGtcmnvL8pQH/AjIdGr1EUPkquKF+KblSaWTJGu8OKb5TbyDsFvpX5cLhf6okqbeAnx"
        + "g4as6w4rs+3KhM4B9msgfGM2tu1N+Xo0xPGdMdewkpZoawTymAXiDup08RLXYGoDZmx4JSUU1YgzxSHtyK/tw6qp+ENa1UMGgnUK"
        + "/ZkiOmxSnM4IoezdPoVtpI+VXff8Zs3g1hUA8jf2m9QEuRPdDqdF3r3ip0J0rgeWeXTe94cCW5PSkDk0wTNC8+VS/nUkGXMJbeQz"
        + "l/3+0z1hhyX0jlISaHa1yKPGtV9ajJ7Xj3/8Wunnw4/mOsUw8PULsYg8c+jbutE+dwdcZ4aXd4OhdWG1W2hn6tU67+GaJbSDf1EF"
        + "61C3CBQyLKxwJEXkEzenvMsL2do5xvwCBaI2t6XTyLx8u3UEDbe+lBbikikqbBCY2VWE/GVMg5Zb4HG3w8MiAsrPZXJWB1esLML2"
        + "oMQj+qF+ecj/QB7AD46sOET3f0D4WnBMq7UBkDtQ1kcHQ+1KVXiSGc8JfTHm0JhuN0292j+Jxg91J0beTvJ/BKnBGXiyInhd5KzR"
        + "rL54qh93O5mtaTQT8qxkJYOm6NJZmq5IJY48ngyhyXr5OCMMUk4OFH/Pj2TpdNpJMUeBQs7E2uap1MnWeKZrwSX+I4slJ0/HeOs7"
        + "tlZKRPnxHlyWgkDXLOHAVxHFhAGHzoPipwMHX7fK4UB+1fG6Ix3m5nkIFeG9zWkqlLC+NvGA+op3rWlHMLPJ8jz/E8FO78QGyjbi"
        + "LSqpNa7TxkG2gz6SENhQ3q5QtkyibdfjnElGpIHWbO6rwlv02F6Y14kdAq7J+ntCjDj+bvhw5whIpqJXzSE4cT1lAfgHFy03klGq"
        + "bVbWCCza0p8oGxUP2CJvODOZmceSQaHVDhCS0fHOB231cYTQfDtL6y8l7nd7mTUmdwoKYUSJTgsUxNeHEzuN+905DVR3MnPfwAvg"
        + "ckAKSFeuwlRBBIl4p1LWOV+TxZ4ypewDGZkA/xrONWAaEX9Gr1MmvzZWo1wFnb+SuMO/nTiK21sFCCLqIV5kWzjpfdcPU1bGFjTa"
        + "PO57kLhq0FPhgwOXU2gzHJXrv7ZGOLDVHZl9tqUKBDhvJULWIrCOKK/AlAWykvL61KhAUOGXLbbqYCKG5UA/7F3UOJPV305BsIDJ"
        + "XcG4ENwDZ8eSEkHCerAzdX/L+Aryy9vjlhX/ue99cLvQIufaJpSwYkCWtjkF79TH9fbkbdJIFN5HqaPA5xdTHT4DB4oX0I8U3AZZ"
        + "kmydfp2hp3+BnDiHA9OioyWxxj0tbahN/oIE8T89e7OX2aLReONoQIrTAqcLN+nSNg85PVpDPGc0iqkrmhoy2/OvyUuAbeolHvgV"
        + "m59epEzkLzU/1E+bFkms/LAoQGmgA7L5f9XfXf8hEGmQgP3ZEmxKRE9XwOQ7u0KekD4aQZGyjP7j83LAArioOwWJeJ9BEUwIz6hf"
        + "7jo0Tz8BlnKsWT1C0krZSKKeVm273mN5vuqB6oYD1XZFZox2G7brC63zybDpiads4wOwBfCMIBjinaMGdCe8uhrWNZADEpWCr57p"
        + "l2pIXSCu/xhX/lwuUX7MdXXZh5X6puBdezFwsr5bFcVtPYG9GNxJ8/9TmhWPq2JXdIldQh8l/sAVVu2BqBMV/x0CSCvWLBtTszOY"
        + "ET8v+PXJD6sjtMsh182KHmjnbzG8eu7I9r7g9NntsjjSsZvIMeGlS3KcxxbNzGCpzTs8KJKpoxFB1duHIe1m8uWKySoNaGITeUNt"
        + "qya0xFT+VY2tNaClYft3TERtD4n3xWJgb1l1ioYisF9UYAAAAA==";
    private static final String[] AD_HOSTS = {
        "doubleclick.net","googlesyndication.com","googleadservices.com","adservice.google.com",
        "amazon-adsystem.com","ads.yahoo.com","adnxs.com","criteo.com","taboola.com","outbrain.com",
        "scorecardresearch.com","moatads.com","adsrvr.org","rubiconproject.com","pubmatic.com",
        "openx.net","smartadserver.com","adcolony.com","applovin.com","unityads.unity3d.com",
        "vungle.com","inmobi.com","mopub.com","chartboost.com","popads.net","propellerads.com",
        "adsterra.com","exoclick.com","juicyads.com","trafficjunky.net","adsco.re","mgid.com"
    };
    private final List<WebView> tabs = new ArrayList<>();
    private int current = 0;
    private FrameLayout container;
    private LinearLayout rootView;
    private FrameLayout bottomWrap;
    private LinearLayout topBar;
    // Fullscreen web video (Telegram / any site): the WebView hands us a
    // custom view; we show it over the page with every bar hidden.
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private long lastRootBackAt;
    private int prevOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private boolean topBarShown = true;
    private int topBarScrollAccum;
    private android.animation.ValueAnimator topBarAnimator;
    private final Handler topBarHandler = new Handler(Looper.getMainLooper());
    private final Runnable topBarShowRunnable = () -> setTopBarShown(true, true);
    private EditText urlBar;
    private android.widget.PopupWindow suggestPopup;
    private final List<String[]> suggestItems = new ArrayList<>();
    private ArrayAdapter<String[]> suggestAdapter;
    private boolean suggestProgrammatic;
    private ProgressBar progress;
    private TextView tabCount;
    private SharedPreferences prefs;
    private boolean night, desktop, adblock = true;
    private boolean blockAdult, antiTrack = true, locationOn;
    private boolean newsFeed = true;  // homepage Google News cards, ON by default
    private DnsProxy dnsProxy;
    private AuthProxy authProxy;
    private String dnsProxyUrl = "";
    private static final String[] TRACKER_HOSTS = {
        "google-analytics.com","googletagmanager.com","connect.facebook.net","facebook.net/tr",
        "analytics.twitter.com","ads-twitter.com","bat.bing.com","clarity.ms","hotjar.com",
        "mixpanel.com","segment.io","segment.com","amplitude.com","fullstory.com","loggly.com",
        "sentry.io","bugsnag.com","newrelic.com","nr-data.net","optimizely.com","crazyegg.com",
        "mouseflow.com","quantserve.com","scorecardresearch.com","chartbeat.com","parsely.com",
        "branch.io","appsflyer.com","adjust.com","kochava.com","singular.net","tenjin.io",
        "onesignal.com","pushwoosh.com","intercom.io","drift.com","crisp.chat","tawk.to",
        "yandex.ru/metrika","mc.yandex.ru","matomo.cloud","plausible.io","fathom.com"
    };
    private static final String[] ADULT_HOSTS = {
        "pornhub.com","xvideos.com","xnxx.com","xhamster.com","redtube.com","youporn.com",
        "tube8.com","spankbang.com","eporner.com","hqporner.com","beeg.com","motherless.com",
        "chaturbate.com","stripchat.com","livejasmin.com","bongacams.com","myfreecams.com",
        "onlyfans.com","fansly.com","manyvids.com","clips4sale.com","adultfriendfinder.com",
        "ashleymadison.com","brazzers.com","bangbros.com","realitykings.com","naughtyamerica.com",
        "playboy.com","penthouse.com","hustler.com","porntrex.com","tnaflix.com","drtuber.com",
        "sunporno.com","txxx.com","vporn.com","porn.com","sex.com","cam4.com","flirt4free.com",
        "imlive.com","streamate.com","camsoda.com","jerkmate.com","stripmen.com","nhentai.net",
        "hanime.tv","rule34.xxx","e621.net","gelbooru.com","danbooru.donmai.us"
    };
    private static final String[] ADULT_KEYWORDS = {
        "porn","xxx","hentai","erotica","camgirl","adultcam","sexcam","fuck","pussy","blowjob"
    };
    // DNS presets: {label, DoH URL} — empty URL = system default.
    private static final String[][] DNS_PRESETS = {
        {"System default", ""},
        {"AdGuard DNS (ad-block)", "https://dns.adguard-dns.com/dns-query"},
        {"AdGuard Family (blocks adult)", "https://family.adguard-dns.com/dns-query"},
        {"Cloudflare (1.1.1.1)", "https://cloudflare-dns.com/dns-query"},
        {"Google (8.8.8.8)", "https://dns.google/dns-query"},
        {"Quad9 (malware block)", "https://dns.quad9.net/dns-query"},
        {"OpenDNS", "https://doh.opendns.com/dns-query"},
    };
    // Search engines in menu order: {label, query URL template, favicon domain}.
    // Google is the default; choice persists as "search_engine" and is
    // covered by settings backup (all SharedPreferences are exported).
    // Picker shows each engine's official favicon (Google s2 service).
    private static final String[][] SEARCH_ENGINES = {
        {"Google", "https://www.google.com/search?q=%s", "google.com"},
        {"DuckDuckGo", "https://duckduckgo.com/?q=%s", "duckduckgo.com"},
        {"Brave", "https://search.brave.com/search?q=%s", "brave.com"},
        {"Yahoo", "https://search.yahoo.com/search?p=%s", "yahoo.com"},
        {"Bing", "https://www.bing.com/search?q=%s", "bing.com"},
        {"Yandex", "https://yandex.com/search/?text=%s", "yandex.com"},
        {"Ecosia", "https://www.ecosia.org/search?q=%s", "ecosia.org"},
        {"Startpage", "https://www.startpage.com/sp/search?query=%s", "startpage.com"},
        {"Perplexity", "https://www.perplexity.ai/search?q=%s", "perplexity.ai"},
        {"Baidu", "https://www.baidu.com/s?wd=%s", "baidu.com"},
    };
    // Font choices: {label, Android family ("" = original default, no
    // custom font), homepage CSS font-family ("" = none)}. Default is
    // selected unless the user picks another; persists as "font_choice"
    // and is covered by settings backup (all SharedPreferences exported).
    private static final String[][] FONTS = {
        {"Default", "", ""},
        {"Roboto", "sans-serif", "Roboto,Arial,sans-serif"},
        {"Serif", "serif", "Georgia,'Times New Roman',serif"},
        {"Monospace", "monospace", "'Courier New',monospace"},
    };
    private String mobileUA;
    // Profiles: each record is {internalId, displayLabel}. Internal id is the
    // ProfileStore name (immutable, holds the isolated cookies/storage);
    // label is user-facing and can be renamed without touching profile data.
    private final List<String[]> profiles = new ArrayList<>();
    private String activeProfileId;
    private boolean suppressSaveTabs;
    // Set when a backup import switches profile and recreates: the live
    // tabs belong to the old profile (already saved under its id), so
    // onSaveInstanceState must not capture them under the new profile.
    private boolean suppressCaptureTabStates;
    private BroadcastReceiver updateReceiver;
    private boolean updateReceiverRegistered;
    private boolean updatePolling;
    private boolean awaitingInstallPermission;
    // Pending <input type=file> callback from onShowFileChooser; must be
    // answered exactly once (chosen Uris, or null on cancel) or the page's
    // file input stays stuck.
    private ValueCallback<Uri[]> fileChooserCallback;
    // Pending website camera/mic request waiting on the Android runtime
    // permission dialog; granted/denied exactly once in the result.
    private PermissionRequest pendingMediaRequest;
    private final Map<String, Bitmap> faviconCache = new HashMap<>();
    private final Set<String> faviconFetching = new HashSet<>();
    // Wallet-request prompt guard: one native approval dialog at a time,
    // and at most one prompt every 5 seconds, so a page cannot spam or
    // stack wallet-open prompts.
    private boolean walletPromptShowing;
    private long lastWalletPromptAt;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("dex", MODE_PRIVATE);
        WebView.setWebContentsDebuggingEnabled(false);
        migrateProxyPassword();
        night = prefs.getBoolean("night", false);
        desktop = prefs.getBoolean("desktop", false);
        adblock = prefs.getBoolean("adblock", true);
        blockAdult = prefs.getBoolean("block_adult", false);
        antiTrack = prefs.getBoolean("anti_track", true);
        locationOn = prefs.getBoolean("location_on", false);
        newsFeed = prefs.getBoolean("news_feed", true);
        loadProfiles();
        deletePendingProfiles();
        applyNetwork(false);
        buildUi();
        restoreTabs();
        if (b == null && getIntent() != null && getIntent().getData() != null)
            newTab(getIntent().getDataString());
        setIntent(new Intent());
        registerUpdateReceiver();
        registerPredictiveBack();
        requestNotificationPermission();
        if (getIntent() != null
                && getIntent().getBooleanExtra("open_update", false))
            checkForUpdates(true);
        else
            checkForUpdates(false);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && intent.getData() != null) newTab(intent.getDataString());
        if (intent != null && intent.getBooleanExtra("open_update", false))
            checkForUpdates(true);
        setIntent(new Intent());
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        if (!suppressCaptureTabStates) captureTabStates();
        super.onSaveInstanceState(out);
    }
    private void captureTabStates() {
        if (tabs.isEmpty() || activeProfileId == null) return;
        List<Bundle> states = new ArrayList<>();
        for (WebView w : tabs) { Bundle b = new Bundle(); w.saveState(b); states.add(b); }
        savedTabStates.put(activeProfileId, states);
        savedTabCurrent.put(activeProfileId, current);
    }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    // Premium pink theme (default/light): pink -> lavender gradient,
    // dark purple text, floating glass pill nav, rounded cards.
    // Night mode keeps a dark purple-pink variant.
    private int themeFg() { return night ? 0xFFFCE4F1 : 0xFF3B174F; }
    private int themeMuted() { return night ? 0xFFD8B4E2 : 0xFF7A4A8C; }
    private int themeAccent() { return night ? 0xFFF48FB1 : 0xFFAD1457; }
    private int fontIndex() {
        String name = prefs.getString("font_choice", "Default");
        for (int i = 0; i < FONTS.length; i++)
            if (FONTS[i][0].equals(name)) return i;
        return 0;  // Default / unknown value fallback
    }
    private String fontName() { return FONTS[fontIndex()][0]; }
    // UI font. Default = the phone's original default typeface (no custom
    // font family applied at all); other choices use that family.
    private Typeface appFont(boolean bold) {
        int style = bold ? Typeface.BOLD : Typeface.NORMAL;
        String family = FONTS[fontIndex()][1];
        return family.isEmpty() ? Typeface.defaultFromStyle(style)
                                : Typeface.create(family, style);
    }
    // Homepage/blocked-page CSS. Default emits no font-family, so the
    // WebView's original default font shows.
    private String fontCss() {
        String css = FONTS[fontIndex()][2];
        return css.isEmpty() ? "" : "font-family:" + css + ";";
    }
    private GradientDrawable gradientBg() {
        GradientDrawable g = new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            night ? new int[]{0xFF1B0F26, 0xFF2A1238, 0xFF170D24}
                  : new int[]{0xFFF8BBD9, 0xFFFBDCEC, 0xFFE8DFF7});
        return g;
    }
    private GradientDrawable pillBg(int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(999));
        g.setColor(fill);
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }
    private GradientDrawable cardBg(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }
    // C-light premium button style (chosen by the user): every tappable
    // row/button in the app is a rounded card cycling light green,
    // light indigo, light pink, with dark purple text and the app font
    // (original default font unless the user picked another in Font).
    private static final int[] C_LIGHT = {0xFFC8E6C9, 0xFFC5CAE9, 0xFFF8BBD9};
    private int cLight(int pos) {
        return C_LIGHT[((pos % C_LIGHT.length) + C_LIGHT.length) % C_LIGHT.length];
    }
    private GradientDrawable cLightBg(int pos, int radiusDp) {
        return cardBg(cLight(pos), 0x99FFFFFF, radiusDp);
    }
    // CSS-style icon animation for EVERY icon/button in the app
    // (owner order 1 Jan 2027: not only Transfer, all of them):
    // gentle pulse + glow + float, staggered by position so they do
    // not move in sync. Transform/alpha only, so layout and
    // neighbours never move. Respects reduced-motion
    // (ANIMATOR_DURATION_SCALE == 0). Tag guard stops recycled list
    // rows / re-styled buttons stacking duplicate animators.
    private void animateIcon(View v, int pos, float scale) {
        if (v == null || "dex-anim".equals(v.getTag())) return;
        v.setTag("dex-anim");
        boolean reducedMotion = android.provider.Settings.Global.getFloat(
            getContentResolver(),
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        if (reducedMotion) return;
        long delay = (Math.abs(pos) % 8) * 140L;
        long dur = 1050L + (Math.abs(pos) % 4) * 160L;
        String[] props = {"scaleX", "scaleY"};
        for (String prop : props) {
            android.animation.ObjectAnimator a =
                android.animation.ObjectAnimator.ofFloat(v, prop, 1f, scale);
            a.setDuration(dur);
            a.setStartDelay(delay);
            a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
            a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
            a.start();
        }
        android.animation.ObjectAnimator glow =
            android.animation.ObjectAnimator.ofFloat(v, "alpha", 0.78f, 1f);
        glow.setDuration(dur - 250);
        glow.setStartDelay(delay);
        glow.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        glow.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        glow.start();
        android.animation.ObjectAnimator floatY =
            android.animation.ObjectAnimator.ofFloat(
                v, "translationY", -dp(2), dp(2));
        floatY.setDuration(dur);
        floatY.setStartDelay(delay);
        floatY.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        floatY.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        floatY.start();
    }
    private void styleRow(TextView t, int pos) {
        animateIcon(t, pos, 1.025f);
        android.graphics.drawable.LayerDrawable bg =
            new android.graphics.drawable.LayerDrawable(
                new Drawable[]{cLightBg(pos, 18)});
        bg.setLayerInset(0, dp(12), dp(4), dp(12), dp(4));
        t.setBackground(bg);
        t.setTextColor(0xFF3B174F);
        t.setTypeface(appFont(false));
        t.setPadding(dp(30), dp(14), dp(30), dp(14));
    }
    private ArrayAdapter<String> cLightAdapter(String[] items) {
        return new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1, items) {
            @Override public View getView(int pos, View convert, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, convert, parent);
                styleRow(t, pos);
                t.setTextSize(16);
                return t;
            }
        };
    }
    private ArrayAdapter<String> cLightSpinnerAdapter(String[] items) {
        return new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, items) {
            @Override public View getView(int pos, View convert, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, convert, parent);
                t.setBackground(cLightBg(pos, 14));
                t.setTextColor(0xFF3B174F);
                t.setTypeface(appFont(true));
                t.setPadding(dp(16), dp(12), dp(16), dp(12));
                animateIcon(t, pos, 1.03f);
                return t;
            }
            @Override public View getDropDownView(int pos, View convert,
                    ViewGroup parent) {
                TextView t = (TextView) super.getDropDownView(pos, convert, parent);
                styleRow(t, pos);
                t.setTextSize(16);
                return t;
            }
        };
    }
    private void styleButton(Button b, int pos) {
        animateIcon(b, pos, 1.05f);
        b.setBackground(cLightBg(pos, 16));
        b.setTextColor(0xFF3B174F);
        b.setTypeface(appFont(true));
        b.setAllCaps(false);
    }
    private void styleInput(EditText e) {
        e.setBackground(cardBg(0xF2FFFFFF, 0x66AD1457, 16));
        e.setTextColor(0xFF3B174F);
        e.setHintTextColor(0xFF7A4A8C);
        e.setTypeface(appFont(false));
        e.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6); lp.bottomMargin = dp(6);
        e.setLayoutParams(lp);
    }
    private void styleDialog(AlertDialog d) {
        try {
            android.widget.ListView lv = d.getListView();
            if (lv != null) {
                lv.setDivider(null);
                lv.setDividerHeight(0);
                lv.setSelector(new android.graphics.drawable.ColorDrawable(0));
                lv.setPadding(0, dp(6), 0, dp(6));
            }
        } catch (Exception ignored) {}
        int[] which = {AlertDialog.BUTTON_POSITIVE,
            AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE};
        for (int i = 0; i < which.length; i++) {
            Button b = d.getButton(which[i]);
            if (b == null) continue;
            styleButton(b, i);
            b.setPadding(dp(14), dp(8), dp(14), dp(8));
            ViewGroup.LayoutParams lp = b.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams m =
                    (ViewGroup.MarginLayoutParams) lp;
                m.leftMargin = dp(4); m.rightMargin = dp(4);
                m.topMargin = dp(4); m.bottomMargin = dp(4);
                b.setLayoutParams(m);
            }
        }
    }
    private class DexDialogBuilder extends AlertDialog.Builder {
        DexDialogBuilder() {
            super(MainActivity.this,
                night ? R.style.DexDialogNight : R.style.DexDialogPink);
        }
        @Override public AlertDialog show() {
            AlertDialog d = super.show();
            styleDialog(d);
            return d;
        }
        @Override public AlertDialog create() {
            AlertDialog d = super.create();
            d.setOnShowListener(x -> styleDialog(d));
            return d;
        }
    }
    private AlertDialog.Builder dialog() {
        return new DexDialogBuilder();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        rootView = root;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(gradientBg());
        // Android 15/16 (targetSdk 36) is edge-to-edge: without this the
        // top URL/tab bar slides underneath the status bar and looks
        // half-cut. Pad the whole UI by the system-bar insets so the bar
        // always sits fully below the status bar (and above nav bar),
        // whether shown, hidden, or mid-animation.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                top = insets.getInsets(WindowInsets.Type.statusBars()).top;
                bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            if (customView != null) v.setPadding(0, 0, 0, 0);
            else v.setPadding(0, top, 0, bottom);
            return insets;
        });
        if (getWindow() != null) {
            getWindow().setStatusBarColor(night ? 0xFF1B0F26 : 0xFFF8BBD9);
            getWindow().setNavigationBarColor(night ? 0xFF170D24 : 0xFFE8DFF7);
            if (!night && Build.VERSION.SDK_INT >= 23)
                getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        LinearLayout bar = new LinearLayout(this);
        topBar = bar;
        topBarShown = true;
        topBarScrollAccum = 0;
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(4), dp(8), dp(2));

        urlBar = new EditText(this);
        urlBar.setHint("Search or type URL");
        urlBar.setSingleLine(true);
        urlBar.setTextSize(14.5f);
        urlBar.setTypeface(appFont(false));
        urlBar.setTextColor(themeFg());
        urlBar.setHintTextColor(themeMuted());
        urlBar.setPadding(dp(12), 0, dp(12), 0);
        urlBar.setBackground(pillBg(night ? 0xCC3A1D52 : 0xCCFFFFFF,
            night ? 0x66F48FB1 : 0x66AD1457));
        urlBar.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        urlBar.setOnEditorActionListener((v, id, e) -> { hideSuggestions(); loadInput(urlBar.getText().toString()); return true; });
        urlBar.setOnFocusChangeListener((v, f) -> {
            if (f) { urlBar.selectAll(); updateSuggestions(); }
            else hideSuggestions();
        });
        urlBar.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {}
            @Override public void afterTextChanged(android.text.Editable e) {
                if (!suggestProgrammatic && urlBar.hasFocus()) updateSuggestions();
            }
        });
        Button lockBtn = toolBtn("🔒", 2, v -> showSiteInfo());
        lockBtn.setContentDescription("Site security and data");
        bar.addView(lockBtn);
        bar.addView(urlBar, new LinearLayout.LayoutParams(0, dp(40), 1));

        bar.addView(toolBtn("⤴", 0, v -> sharePage()));
        Button extBtn = toolBtn("\uD83E\uDDE9", 1, v -> showWalletPicker());
        extBtn.setTextSize(16);
        extBtn.setContentDescription("Extensions / Wallets");
        bar.addView(extBtn);
        tabCount = tabsBtn();
        bar.addView(tabCount);
        bar.addView(settingsBtn());
        root.addView(bar);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        if (Build.VERSION.SDK_INT >= 21)
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(themeAccent()));
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));

        container = new FrameLayout(this);
        root.addView(container, new LinearLayout.LayoutParams(-1, 0, 1));

        // Floating glass pill bottom navigation (Morphe-style).
        bottomWrap = new FrameLayout(this);
        bottomWrap.setPadding(dp(10), dp(3), dp(10), dp(6));
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER);
        bottom.setPadding(dp(6), dp(3), dp(6), dp(3));
        bottom.setBackground(pillBg(night ? 0xE62A1238 : 0xE6FDEBF4,
            night ? 0x88F48FB1 : 0x88FFFFFF));
        if (Build.VERSION.SDK_INT >= 21) bottom.setElevation(dp(10));
        Button homeBtn = navBtn("⌂", "Home", 2, v -> goHome());
        homeBtn.setOnLongClickListener(v -> { showHomepageDialog(); return true; });
        bottom.addView(homeBtn, weight());
        bottom.addView(navBtn("↻", "Reload", 3, v -> web().reload()), weight());
        Button transferBtn = navBtn("\u21C5", "Transfer", 5,
            v -> openTransfer());
        transferBtn.setContentDescription(
            "File Transfer. Opens Dexter Drop Transfer.");
        bottom.addView(transferBtn, weight());
        bottom.addView(navBtn("＋", "New tab", 4, v -> newTab(HOME)), weight());
        bottomWrap.addView(bottom, new FrameLayout.LayoutParams(-1, dp(60)));
        root.addView(bottomWrap);
        setContentView(root);
        root.requestApplyInsets();
    }

    // Chrome-style top bar: scrolling down a page hides the URL/tab bar
    // to give the page more room; scrolling up (or reaching the top)
    // brings it back. Height is animated so the page does not jump.
    private void setTopBarShown(boolean show, boolean animate) {
        if (topBar == null) return;
        if (show) topBarHandler.removeCallbacks(topBarShowRunnable);
        if (show == topBarShown && animate
                && topBarAnimator == null) return;
        topBarShown = show;
        // Never let two height animations fight: a cancelled/stale one
        // can freeze the bar at a partial (half-cut) height.
        if (topBarAnimator != null) {
            android.animation.ValueAnimator old = topBarAnimator;
            topBarAnimator = null;
            old.cancel();
        }
        topBarScrollAccum = 0;
        final int full = dp(46); // 40dp bar + 4dp top + 2dp bottom padding
        ViewGroup.LayoutParams lp = topBar.getLayoutParams();
        if (lp == null) lp = new LinearLayout.LayoutParams(-1, full);
        if (!animate) {
            lp.height = show ? full : 0;
            topBar.setLayoutParams(lp);
            topBar.setVisibility(show ? View.VISIBLE : View.GONE);
            topBar.setAlpha(1f);
            return;
        }
        final int from = topBar.getVisibility() == View.VISIBLE
            ? Math.max(0, topBar.getHeight()) : 0;
        final int to = show ? full : 0;
        if (show) topBar.setVisibility(View.VISIBLE);
        final android.animation.ValueAnimator anim =
            android.animation.ValueAnimator.ofInt(from, to);
        topBarAnimator = anim;
        anim.setDuration(180);
        anim.addUpdateListener(a -> {
            ViewGroup.LayoutParams p = topBar.getLayoutParams();
            p.height = (Integer) a.getAnimatedValue();
            topBar.setLayoutParams(p);
            topBar.setAlpha(full == 0 ? 1f
                : Math.max(0f, Math.min(1f, p.height / (float) full)));
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (topBarAnimator != anim) return; // superseded
                topBarAnimator = null;
                // Snap to the exact end state: full height or fully gone,
                // never left at a partial height.
                ViewGroup.LayoutParams p = topBar.getLayoutParams();
                p.height = topBarShown ? full : 0;
                topBar.setLayoutParams(p);
                topBar.setVisibility(topBarShown ? View.VISIBLE : View.GONE);
                topBar.setAlpha(1f);
            }
        });
        anim.start();
    }

    private void onWebScroll(WebView v, int scrollY, int oldScrollY) {
        if (v == null || tabs.isEmpty() || v != web()) return;
        if (urlBar != null && urlBar.hasFocus()) {
            setTopBarShown(true, true);
            return;
        }
        if (scrollY <= dp(8)) { // at/near the top: always show
            setTopBarShown(true, true);
            return;
        }
        int dy = scrollY - oldScrollY;
        if (dy == 0) return;
        // Accumulate so small jitter does not flicker the bar; a clear
        // scroll in one direction (~24dp) toggles it, like Chrome.
        if ((dy > 0 && topBarScrollAccum < 0)
                || (dy < 0 && topBarScrollAccum > 0))
            topBarScrollAccum = 0;
        topBarScrollAccum += dy;
        if (topBarScrollAccum > dp(24) && topBarShown) setTopBarShown(false, true);
        else if (topBarScrollAccum < -dp(24) && !topBarShown) setTopBarShown(true, true);
        // Hide only while scrolling: once scrolling stops for ~400ms,
        // bring the bar back (scrolling up / reaching top shows sooner).
        if (!topBarShown) {
            topBarHandler.removeCallbacks(topBarShowRunnable);
            topBarHandler.postDelayed(topBarShowRunnable, 400);
        }
    }

    private Button toolBtn(String t, int pos, View.OnClickListener l) {
        Button b = btn(t, l);
        b.setTextSize(18);
        b.setPadding(0, 0, 0, 0);
        b.setBackground(cLightBg(pos, 999));
        b.setTextColor(0xFF3B174F);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
        lp.leftMargin = dp(5);
        b.setLayoutParams(lp);
        animateIcon(b, pos, 1.12f);
        return b;
    }

    // Top-bar settings gear (Flaticon): opens the same menu the old
    // hamburger button opened.
    private ImageButton settingsBtn() {
        ImageButton b = new ImageButton(this);
        b.setImageResource(R.drawable.ic_menu_settings);
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        b.setBackground(cLightBg(3, 999));
        b.setContentDescription("Settings menu");
        b.setOnClickListener(v -> showMenu());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
        lp.leftMargin = dp(5);
        b.setLayoutParams(lp);
        animateIcon(b, 3, 1.12f);
        return b;
    }

    // Prominent top-bar Tabs button: Flaticon tabs icon + "Tabs N",
    // opens the tab switcher. Accent-pink fill so it stands out from
    // the plain share/copy/menu pills, but still compact (76x38dp).
    private Button tabsBtn() {
        Button b = btn("Tabs 1", v -> showTabs());
        b.setTextSize(13.5f);
        b.setTextColor(0xFF3B174F);
        b.setPadding(dp(4), 0, dp(4), 0);
        b.setBackground(cLightBg(2, 999));
        Drawable icon = getResources().getDrawable(R.drawable.ic_menu_tabs);
        icon.setBounds(0, 0, dp(19), dp(19));
        b.setCompoundDrawables(icon, null, null, null);
        b.setCompoundDrawablePadding(dp(3));
        b.setContentDescription("Tabs, 1 open. Tap to switch tabs.");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(76), dp(38));
        lp.leftMargin = dp(5);
        b.setLayoutParams(lp);
        animateIcon(b, 2, 1.07f);
        return b;
    }

    private void updateTabButton() {
        if (tabCount == null) return;
        int n = Math.max(1, tabs.size());
        tabCount.setText("Tabs " + n);
        tabCount.setContentDescription(
            "Tabs, " + n + " open. Tap to switch tabs.");
    }

    private String currentUrl() {
        String u = tabs.isEmpty() ? null : web().getUrl();
        if (u == null || u.startsWith("dex://")) {
            String t = urlBar == null ? "" : urlBar.getText().toString().trim();
            return t.startsWith("http") ? t : "";
        }
        return u;
    }

    private void sharePage() {
        String u = currentUrl();
        if (u.isEmpty()) { toast("Open a website first"); return; }
        Intent s = new Intent(Intent.ACTION_SEND);
        s.setType("text/plain");
        s.putExtra(Intent.EXTRA_SUBJECT, web().getTitle());
        s.putExtra(Intent.EXTRA_TEXT, u);
        startActivity(Intent.createChooser(s, "Share"));
    }


    // ---------- Address-bar suggestions (Chrome-style) ----------
    // While typing: search suggestion first, then matching bookmarks and
    // history (title + URL + favicon). Tap a row to open it; tap the
    // arrow to fill the address bar with that text instead.
    private void hideSuggestions() {
        if (suggestPopup != null && suggestPopup.isShowing())
            suggestPopup.dismiss();
    }

    private void updateSuggestions() {
        if (urlBar == null || !urlBar.hasFocus()) { hideSuggestions(); return; }
        String q = urlBar.getText().toString().trim();
        String ql = q.toLowerCase(Locale.ROOT);
        suggestItems.clear();
        if (!q.isEmpty())
            suggestItems.add(new String[]{q, "Search with " + searchEngineName(), "search"});
        Set<String> seen = new HashSet<>();
        int added = 0;
        for (String key : new String[]{"bookmarks", "history"}) {
            for (String[] item : readList(key)) {
                if (added >= 8) break;
                String title = item[0], url = item[1];
                if (!seen.add(url)) continue;
                if (!ql.isEmpty()
                        && !title.toLowerCase(Locale.ROOT).contains(ql)
                        && !url.toLowerCase(Locale.ROOT).contains(ql)) continue;
                suggestItems.add(new String[]{title, url, key});
                added++;
            }
        }
        if (suggestItems.isEmpty()) { hideSuggestions(); return; }
        if (suggestPopup == null) {
            ListView list = new ListView(this);
            list.setDividerHeight(0);
            list.setBackground(pillBg(night ? 0xF22A1238 : 0xF2FFFFFF,
                night ? 0x88F48FB1 : 0x66AD1457));
            suggestAdapter = new ArrayAdapter<String[]>(this, 0, suggestItems) {
                @Override public View getView(int pos, View convert, ViewGroup parent) {
                    String[] item = suggestItems.get(pos);
                    LinearLayout row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(12), dp(8), dp(6), dp(8));
                    TextView icon = new TextView(MainActivity.this);
                    icon.setGravity(Gravity.CENTER);
                    icon.setTextSize(17);
                    String host = "";
                    try { host = Uri.parse(item[1]).getHost(); } catch (Exception ignored) {}
                    if ("search".equals(item[2])) {
                        icon.setText("\\uD83D\\uDD0D");
                    } else if (host != null && faviconCache.containsKey(host)) {
                        BitmapDrawable bd = new BitmapDrawable(getResources(), faviconCache.get(host));
                        bd.setBounds(0, 0, dp(24), dp(24));
                        icon.setCompoundDrawables(bd, null, null, null);
                        icon.setText("");
                    } else {
                        icon.setText("bookmarks".equals(item[2]) ? "\\u2605" : "\\uD83D\\uDD53");
                        if (host != null && !host.isEmpty()) loadFavicon(host, this);
                    }
                    animateIcon(icon, pos, 1.14f);
                    row.addView(icon, new LinearLayout.LayoutParams(dp(34), dp(34)));
                    LinearLayout texts = new LinearLayout(MainActivity.this);
                    texts.setOrientation(LinearLayout.VERTICAL);
                    TextView title = new TextView(MainActivity.this);
                    title.setText(item[0]);
                    title.setTextSize(15);
                    title.setTextColor(themeFg());
                    title.setSingleLine(true);
                    title.setEllipsize(TextUtils.TruncateAt.END);
                    TextView sub = new TextView(MainActivity.this);
                    sub.setText(item[1]);
                    sub.setTextSize(12.5f);
                    sub.setTextColor(themeMuted());
                    sub.setSingleLine(true);
                    sub.setEllipsize(TextUtils.TruncateAt.END);
                    texts.addView(title);
                    texts.addView(sub);
                    row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
                    TextView arrow = new TextView(MainActivity.this);
                    arrow.setText("\\u2196");
                    arrow.setTextSize(20);
                    arrow.setGravity(Gravity.CENTER);
                    arrow.setTextColor(themeMuted());
                    arrow.setContentDescription("Fill address bar");
                    arrow.setOnClickListener(v -> {
                        suggestProgrammatic = true;
                        urlBar.setText("search".equals(item[2]) ? item[0] : item[1]);
                        urlBar.setSelection(urlBar.getText().length());
                        suggestProgrammatic = false;
                        updateSuggestions();
                    });
                    animateIcon(arrow, pos + 3, 1.14f);
                    row.addView(arrow, new LinearLayout.LayoutParams(dp(44), dp(44)));
                    row.setOnClickListener(v -> {
                        hideSuggestions();
                        urlBar.clearFocus();
                        if ("search".equals(item[2])) loadInput(item[0]);
                        else load(item[1]);
                    });
                    return row;
                }
            };
            list.setAdapter(suggestAdapter);
            suggestPopup = new android.widget.PopupWindow(list,
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, false);
            suggestPopup.setOutsideTouchable(true);
            suggestPopup.setInputMethodMode(
                android.widget.PopupWindow.INPUT_METHOD_NOT_NEEDED);
        }
        suggestAdapter.notifyDataSetChanged();
        int width = rootView == null ? urlBar.getWidth() : rootView.getWidth();
        suggestPopup.setWidth(Math.max(dp(280), width - dp(16)));
        if (!suggestPopup.isShowing() && topBar != null)
            suggestPopup.showAsDropDown(topBar, dp(8), dp(2));
    }

    private void copyUrl() {
        String u = currentUrl();
        if (u.isEmpty()) { toast("Open a website first"); return; }
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
            .setPrimaryClip(ClipData.newPlainText("url", u));
        toast("URL copied");
    }

    // Always show the real URL in the address bar (SPA sites like X
    // change URL without a full page load, so update on every signal).
    private void syncUrlBar(WebView v, String u) {
        if (v == null || tabs.isEmpty() || v != web() || u == null) return;
        if (urlBar.hasFocus()) return; // don't fight the user typing
        urlBar.setText(u.startsWith("dex://") ? "" : u);
        urlBar.setSelection(0);
    }

    private Button navBtn(String icon, String label, int pos,
                          View.OnClickListener l) {
        Button b = btn("", l);
        // Bigger, easier-to-tap bottom nav: ~22sp icon over 13sp label.
        android.text.SpannableString s =
            new android.text.SpannableString(icon + "\n" + label);
        s.setSpan(new android.text.style.AbsoluteSizeSpan(22, true),
            0, icon.length(), 0);
        s.setSpan(new android.text.style.AbsoluteSizeSpan(13, true),
            icon.length() + 1, s.length(), 0);
        b.setText(s);
        b.setTextSize(13);
        b.setLineSpacing(0, 1.0f);
        b.setPadding(0, dp(3), 0, dp(3));
        b.setBackground(cLightBg(pos, 18));
        b.setTextColor(0xFF3B174F);
        animateIcon(b, pos, 1.08f);
        return b;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(54), 1);
        lp.leftMargin = dp(3); lp.rightMargin = dp(3);
        return lp;
    }

    private Button btn(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t); b.setTextSize(16); b.setOnClickListener(l);
        b.setAllCaps(false);
        b.setTypeface(appFont(true));
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setTextColor(themeFg());
        return b;
    }

    private WebView web() { return tabs.get(current); }

    @SuppressWarnings("deprecation") // setSavePassword/setSaveFormData, see below
    private WebView makeWebView() {
        WebView w = new WebView(this);
        if (profilesSupported()) {
            // Must be set before any content loads so this tab uses the
            // active profile's isolated cookies/storage (its own logins).
            try {
                ProfileStore.getInstance().getOrCreateProfile(activeProfileId);
                WebViewCompat.setProfile(w, activeProfileId);
            } catch (Exception ignored) {}
        }
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        // Security (v2.1): web content must never reach local files or
        // content providers. File upload still works through the system
        // file picker (onShowFileChooser), which needs none of these.
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        // Password / form saving: WebView (via Android Autofill on modern
        // versions) stores saved logins inside this tab's profile, so each
        // profile keeps its own passwords, isolated from the others.
        // setSavePassword/setSaveFormData are deprecated no-ops on new
        // WebViews but still honoured by older ones, so set them anyway.
        s.setSavePassword(true);
        s.setSaveFormData(true);
        if (Build.VERSION.SDK_INT >= 26) {
            w.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
            w.setAutofillHints(View.AUTOFILL_HINT_USERNAME, View.AUTOFILL_HINT_PASSWORD);
        }
        // Passkeys (WebAuthn) for websites: FOR_BROWSER asks Android to
        // allow passkey calls for any site (browser mode). Android may
        // still restrict this to privileged/approved browsers, so the
        // menu also has a Custom Tab fallback. Guarded: older WebViews
        // without the feature simply skip it, never crash.
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION))
                WebSettingsCompat.setWebAuthenticationSupport(s,
                    WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER);
        } catch (Exception ignored) {}
        // Wallet bridge: native side of the provider shim. Global --
        // same bridge for every profile/tab.
        w.addJavascriptInterface(new WalletBridge(w), "DexWalletBridge");
        w.addJavascriptInterface(new BlobBridge(w), "DexBlobBridge");
        // Inject the shim before page scripts where the WebView supports
        // document-start scripts; onPageStarted/Finished re-inject as a
        // fallback for older WebViews.
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT))
                WebViewCompat.addDocumentStartJavaScript(w, VIDEO_JS, Collections.singleton("*"));
                WebViewCompat.addDocumentStartJavaScript(w, WALLET_SHIM_JS,
                    Collections.singleton("*"));
        } catch (Exception ignored) {}
        mobileUA = s.getUserAgentString().replace("; wv", ""); // sites reject WebView UA as "no HTML5"
        applyUa(s);
        if (Build.VERSION.SDK_INT >= 29) s.setForceDark(night ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
        CookieManager cm = activeCookieManager();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(w, !antiTrack);

        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("dex://add-shortcut")) { showAddShortcut(); return true; }
                if (blockAdult && isAdult(r.getUrl().getHost())) {
                    toast("🔞 Blocked by adult-content filter");
                    v.loadDataWithBaseURL(null, blockedPage(u), "text/html", "utf-8", null);
                    return true;
                }
                if (u.startsWith("dex://") || u.startsWith("about:")
                        || u.startsWith("blob:") || u.startsWith("data:"))
                    return false;
                // App links (t.me, wa.me, wallet links...) tapped by the
                // user open in their app first; if the app is missing
                // the page loads here as before.
                if ((u.startsWith("http://") || u.startsWith("https://"))) {
                    if (r.hasGesture() && r.isForMainFrame()
                            && openAppLink(r.getUrl())) return true;
                    return false;
                }
                // External schemes leave the browser only on a real user
                // tap. file:// and javascript: stay blocked so a page
                // cannot reach local files or run script via navigation.
                String scheme = r.getUrl().getScheme();
                if (r.hasGesture() && scheme != null
                        && !scheme.equals("file") && !scheme.equals("javascript")) {
                    openExternalScheme(u, scheme);
                }
                return true;
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler handler, SslError error) {
                // Never bypass a certificate error -- no "continue anyway".
                handler.cancel();
                toast("\u26a0\ufe0f Blocked: this site's security certificate is not valid");
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("dex://home")) return homeResponse();
                // Homepage news feed: Google News RSS has no CORS header, so
                // fetch it natively and re-serve the XML to the homepage JS.
                if (!r.isForMainFrame() && u.startsWith(NEWS_RSS_PREFIX))
                    return newsRssResponse(u);
                if (blockAdult && isAdult(r.getUrl().getHost()))
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                if (antiTrack && isTracker(r.getUrl().getHost()))
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                if (adblock && isAd(r.getUrl().getHost()))
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
                int idx = tabs.indexOf(v);
                if (idx < 0) return true;
                String url = v.getUrl();
                WebView fresh = makeWebView();
                tabs.set(idx, fresh);
                destroyTab(v);  // detach from parent before destroying
                fresh.loadUrl(url == null ? HOME : url);
                if (idx == current) showCurrent();
                toast("Tab crashed \u2014 reloaded");
                return true;
            }
            @Override public void onPageStarted(WebView v, String u, Bitmap favicon) {
                if (u != null && u.startsWith("http")) { v.evaluateJavascript(WALLET_SHIM_JS, null); v.evaluateJavascript(VIDEO_JS, null); }
                syncUrlBar(v, u);
                if (!tabs.isEmpty() && v == web()) setTopBarShown(true, true);
            }
            @Override public void doUpdateVisitedHistory(WebView v, String u, boolean isReload) {
                syncUrlBar(v, u);
            }
            @Override public void onPageFinished(WebView v, String u) {
                if (u != null && u.startsWith("http")) v.evaluateJavascript(WALLET_SHIM_JS, null);
                if (v == web()) { syncUrlBar(v, u); progress.setVisibility(View.GONE); }
                if (!u.startsWith("dex://")) addHistory(v.getTitle(), u);
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                if (v == web()) { progress.setProgress(p); progress.setVisibility(p >= 100 ? View.GONE : View.VISIBLE); }
            }
            @Override public void onGeolocationPermissionsShowPrompt(String origin,
                    GeolocationPermissions.Callback cb) {
                if (!locationOn) { cb.invoke(origin, false, false); return; }
                dialog()
                    .setTitle("📍 Location")
                    .setMessage(origin + " wants your location. Allow?")
                    .setPositiveButton("Allow", (d, i) -> cb.invoke(origin, true, false))
                    .setNegativeButton("Deny", (d, i) -> cb.invoke(origin, false, false))
                    .setOnCancelListener(d -> cb.invoke(origin, false, false))
                    .show();
            }
            @Override public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> handleMediaPermission(request));
            }
            @Override public void onPermissionRequestCanceled(PermissionRequest request) {
                if (pendingMediaRequest == request) pendingMediaRequest = null;
            }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                return launchFileChooser(cb, params);
            }
            @Override public void onShowCustomView(View view, CustomViewCallback cb) {
                showFullscreenView(view, cb,
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            }
            @Override public void onShowCustomView(View view, int requestedOrientation,
                    CustomViewCallback cb) {
                showFullscreenView(view, cb, requestedOrientation);
            }
            @Override public boolean onCreateWindow(WebView v, boolean isDialog,
                    boolean isUserGesture, Message resultMsg) {
                // window.open / target=_blank (wallet popups, OAuth):
                // open as a proper new tab instead of dropping it.
                WebView popup = makeWebView();
                tabs.add(popup);
                current = tabs.size() - 1;
                showCurrent();
                WebView.WebViewTransport transport =
                    (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(popup);
                resultMsg.sendToTarget();
                return true;
            }
            @Override public void onHideCustomView() {
                hideFullscreenView();
            }
        });
        w.setDownloadListener((url, ua, cd, mime, len) -> download(w, url, ua, cd, mime));
        // Chrome-style: hide top URL/tab bar on scroll down, show on up.
        w.setOnScrollChangeListener((v, scrollX, scrollY, oldX, oldY) ->
            onWebScroll(w, scrollY, oldY));
        w.setOnLongClickListener(v -> {
            WebView.HitTestResult r = w.getHitTestResult();
            if (r != null && r.getExtra() != null && (r.getType() == WebView.HitTestResult.SRC_ANCHOR_TYPE
                    || r.getType() == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE)) {
                String link = r.getExtra();
                dialog().setTitle(link)
                    .setAdapter(cLightAdapter(new String[]{"Open in new tab", "Copy link", "Download"}), (d, i) -> {
                        if (i == 0) newTab(link);
                        else if (i == 1) ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                                .setPrimaryClip(ClipData.newPlainText("link", link));
                        else download(w, link, w.getSettings().getUserAgentString(), null, null);
                    }).show();
                return true;
            }
            return false;
        });
        return w;
    }



    // ---------- Fullscreen web video (Telegram / any site) ----------
    // No protected-media/DRM permission is requested: plain web video
    // (Telegram, YouTube embeds, mp4/HLS players) needs none. The page
    // asks for fullscreen, WebView gives us its video view, and we show
    // it over the page with the top/bottom bars and system bars hidden.
    // Phone back exits fullscreen first (see handleBack).
    private void showFullscreenView(View view, WebChromeClient.CustomViewCallback cb,
            int requestedOrientation) {
        if (view == null) { if (cb != null) cb.onCustomViewHidden(); return; }
        if (customView != null) hideFullscreenView(); // never stack two
        customView = view;
        customViewCallback = cb;
        view.setBackgroundColor(Color.BLACK);
        ViewGroup parent = (ViewGroup) view.getParent();
        if (parent != null) parent.removeView(view);
        container.setBackgroundColor(Color.BLACK);
        container.addView(view, new FrameLayout.LayoutParams(-1, -1));
        if (topBar != null) topBar.setVisibility(View.GONE);
        if (progress != null) progress.setVisibility(View.GONE);
        if (bottomWrap != null) bottomWrap.setVisibility(View.GONE);
        if (rootView != null) rootView.setPadding(0, 0, 0, 0);
        prevOrientation = getRequestedOrientation();
        setRequestedOrientation(requestedOrientation
            != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ? requestedOrientation
            : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        if (getWindow() != null) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setSystemBarsVisible(false);
        }
    }

    private void hideFullscreenView() {
        if (customView == null) return;
        View view = customView;
        WebChromeClient.CustomViewCallback cb = customViewCallback;
        customView = null;
        customViewCallback = null;
        ViewGroup parent = (ViewGroup) view.getParent();
        if (parent != null) parent.removeView(view);
        container.setBackgroundColor(Color.TRANSPARENT);
        if (bottomWrap != null) bottomWrap.setVisibility(View.VISIBLE);
        setTopBarShown(true, false);
        if (rootView != null) rootView.requestApplyInsets();
        setRequestedOrientation(prevOrientation);
        if (getWindow() != null) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setSystemBarsVisible(true);
        }
        // Tell the page fullscreen ended (fields already cleared, so a
        // re-entrant onHideCustomView() from this call is a no-op).
        if (cb != null) cb.onCustomViewHidden();
    }

    private void setSystemBarsVisible(boolean visible) {
        if (getWindow() == null) return;
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController c = decor.getWindowInsetsController();
            if (c != null) {
                if (visible) {
                    c.show(WindowInsets.Type.statusBars()
                        | WindowInsets.Type.navigationBars());
                } else {
                    c.setSystemBarsBehavior(
                        android.view.WindowInsetsController
                            .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    c.hide(WindowInsets.Type.statusBars()
                        | WindowInsets.Type.navigationBars());
                }
            }
        } else {
            int flags = visible
                ? (!night && Build.VERSION.SDK_INT >= 23
                    ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0)
                : View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
            decor.setSystemUiVisibility(flags);
        }
        if (visible && !night && Build.VERSION.SDK_INT >= 23
                && Build.VERSION.SDK_INT < 30) {
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    // Website camera / microphone (getUserMedia): ask per origin first,
    // then the Android runtime permission, then grant only the resources
    // the site asked for (video and/or audio capture).
    private void handleMediaPermission(final PermissionRequest request) {
        final List<String> resources = new ArrayList<>();
        final List<String> runtime = new ArrayList<>();
        for (String r : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                resources.add(r);
                if (checkSelfPermission(Manifest.permission.CAMERA)
                        != PackageManager.PERMISSION_GRANTED)
                    runtime.add(Manifest.permission.CAMERA);
            } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                resources.add(r);
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED)
                    runtime.add(Manifest.permission.RECORD_AUDIO);
            }
        }
        if (resources.isEmpty()) { request.deny(); return; }
        String origin = request.getOrigin() == null ? "This site"
                : request.getOrigin().toString();
        boolean cam = resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE);
        boolean mic = resources.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE);
        String what = cam && mic ? "camera and microphone"
                : cam ? "camera" : "microphone";
        dialog()
            .setTitle((cam ? "📷 " : "🎤 ") + "Camera & microphone")
            .setMessage(origin + " wants to use your " + what + ". Allow?")
            .setPositiveButton("Allow", (d, i) -> {
                if (runtime.isEmpty()) {
                    request.grant(resources.toArray(new String[0]));
                } else {
                    if (pendingMediaRequest != null) pendingMediaRequest.deny();
                    pendingMediaRequest = request;
                    requestPermissions(runtime.toArray(new String[0]), REQ_MEDIA);
                }
            })
            .setNegativeButton("Deny", (d, i) -> request.deny())
            .setOnCancelListener(d -> request.deny())
            .show();
    }

    @Override public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_STORAGE) {
            WebView source = pendingDownloadSource == null
                    ? null : pendingDownloadSource.get();
            boolean sourceGone = pendingDownloadSource != null && source == null;
            // Source tab closed while the dialog was open: its WebView
            // may be destroyed but not yet collected, so a blob retry
            // on it can crash. Only retry if it is still an open tab.
            if (!sourceGone && source != null && pendingDownloadUrl != null
                    && pendingDownloadUrl.startsWith("blob:")
                    && !tabs.contains(source))
                sourceGone = true;
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    && pendingDownloadUrl != null) {
                if (sourceGone) toast("Download failed");
                else download(source, pendingDownloadUrl, pendingDownloadUa,
                        pendingDownloadCd, pendingDownloadMime);
            } else toast("Download needs storage permission on this Android version");
            pendingDownloadUrl = null;
            pendingDownloadSource = null;
            return;
        }
        if (requestCode != REQ_MEDIA || pendingMediaRequest == null) return;
        PermissionRequest request = pendingMediaRequest;
        pendingMediaRequest = null;
        List<String> granted = new ArrayList<>();
        for (String r : request.getResources()) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)
                    && checkSelfPermission(Manifest.permission.CAMERA)
                            == PackageManager.PERMISSION_GRANTED)
                granted.add(r);
            else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)
                    && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                            == PackageManager.PERMISSION_GRANTED)
                granted.add(r);
        }
        if (granted.isEmpty()) request.deny();
        else request.grant(granted.toArray(new String[0]));
    }

    // Phone back button: fullscreen first, then website history, then
    // close the tab, then go home. At the root (single tab on the home
    // page) the first back only warns; a second back within 2 seconds
    // exits the app, so one accidental press never closes it.
    private boolean handleBack() {
        if (customView != null) { hideFullscreenView(); return true; }
        if (tabs.isEmpty()) return false;
        WebView w = web();
        if (w.canGoBack()) { w.goBack(); return true; }
        if (tabs.size() > 1) {
            tabs.remove(current).destroy();
            current = Math.max(0, Math.min(current, tabs.size() - 1));
            showCurrent();
            return true;
        }
        String u = w.getUrl();
        if (u != null && !u.startsWith("dex://home")) { goHome(); return true; }
        long now = System.currentTimeMillis();
        if (now - lastRootBackAt < 2000) return false;
        lastRootBackAt = now;
        showExitToast();
        return true;
    }

    // Root-back warning: DexBrowser app icon + text in a small pill.
    // Custom toast views are deprecated on newer Android, so any
    // failure falls back to a plain toast with the same text.
    @SuppressWarnings("deprecation")
    private void showExitToast() {
        String msg = "Double back to close DexBrowser";
        try {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(Color.parseColor("#3B174F"));
            bg.setCornerRadius(dp(999));
            bg.setStroke(dp(1), Color.parseColor("#F8BBD9"));
            row.setBackground(bg);
            row.setPadding(dp(14), dp(10), dp(18), dp(10));
            ImageView icon = new ImageView(this);
            icon.setImageResource(R.mipmap.ic_launcher);
            LinearLayout.LayoutParams ip =
                new LinearLayout.LayoutParams(dp(26), dp(26));
            ip.rightMargin = dp(10);
            animateIcon(icon, 1, 1.14f);
            row.addView(icon, ip);
            TextView t = new TextView(this);
            t.setText(msg);
            t.setTextColor(Color.WHITE);
            t.setTextSize(14);
            row.addView(t);
            Toast toast = new Toast(this);
            toast.setDuration(Toast.LENGTH_SHORT);
            toast.setView(row);
            toast.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL,
                0, dp(80));
            toast.show();
        } catch (Exception e) {
            toast(msg);
        }
    }

    // Android 13+ predictive back: onBackPressed() alone is bypassed, so
    // register the system callback too (same handleBack logic).
    private void registerPredictiveBack() {
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                () -> { if (!handleBack()) finish(); });
        }
    }

    // Real file upload for <input type=file>: any file / video / image.
    // Honours the page's accept types and multiple selection, and always
    // answers the callback exactly once (Uris, or null when cancelled).
    private boolean launchFileChooser(ValueCallback<Uri[]> cb, WebChromeClient.FileChooserParams params) {
        if (fileChooserCallback != null) fileChooserCallback.onReceiveValue(null);
        fileChooserCallback = cb;

        // Normalise accept types: "image/*" stays, ".mp4" becomes
        // "video/mp4", empty / unknown becomes "*/*" (any file).
        LinkedHashSet<String> types = new LinkedHashSet<>();
        if (params != null && params.getAcceptTypes() != null) {
            for (String raw : params.getAcceptTypes()) {
                if (raw == null) continue;
                for (String part : raw.split(",")) {
                    String t = part.trim().toLowerCase(java.util.Locale.US);
                    if (t.isEmpty()) continue;
                    if (t.contains("/")) { types.add(t); continue; }
                    String ext = t.startsWith(".") ? t.substring(1) : t;
                    String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                    types.add(mime != null ? mime : "*/*");
                }
            }
        }
        if (types.isEmpty() || types.contains("*/*")) {
            types.clear();
            types.add("*/*");
        }
        boolean multiple = params != null
                && params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;

        // ACTION_OPEN_DOCUMENT first (system file picker, no storage
        // permission needed); ACTION_GET_CONTENT as fallback.
        for (String action : new String[]{Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT}) {
            try {
                Intent intent = new Intent(action);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                if (types.size() == 1) {
                    intent.setType(types.iterator().next());
                } else {
                    intent.setType("*/*");
                    intent.putExtra(Intent.EXTRA_MIME_TYPES,
                            types.toArray(new String[0]));
                }
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                CharSequence title = params != null ? params.getTitle() : null;
                // Open the system document picker directly; only the
                // GET_CONTENT fallback goes through a chooser.
                startActivityForResult(
                        Intent.ACTION_OPEN_DOCUMENT.equals(action) ? intent
                                : Intent.createChooser(intent,
                                        title != null && title.length() > 0 ? title : "Choose file"),
                        REQ_FILE_CHOOSER);
                return true;
            } catch (Exception ignored) {
                // No picker for this action; try the fallback.
            }
        }
        fileChooserCallback = null;
        cb.onReceiveValue(null);
        toast("No file picker available");
        return true;
    }

    private void applyUa(WebSettings s) {
        if (desktop) s.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36");
        else if (mobileUA != null) s.setUserAgentString(mobileUA);
    }

    private boolean isAd(String host) {
        if (host == null) return false;
        for (String h : AD_HOSTS) if (host.equals(h) || host.endsWith("." + h)) return true;
        return false;
    }

    private boolean hostMatches(String host, String[] list) {
        if (host == null) return false;
        for (String h : list) {
            String d = h.split("/")[0];
            if (host.equals(d) || host.endsWith("." + d)) return true;
        }
        return false;
    }
    private boolean isTracker(String host) { return hostMatches(host, TRACKER_HOSTS); }
    private boolean isAdult(String host) {
        if (host == null) return false;
        if (hostMatches(host, ADULT_HOSTS)) return true;
        String h = host.toLowerCase(java.util.Locale.US);
        for (String k : ADULT_KEYWORDS) if (h.contains(k)) return true;
        return false;
    }
    private String blockedPage(String url) {
        String bg = night
            ? "linear-gradient(180deg,#1B0F26,#2A1238)"
            : "linear-gradient(180deg,#F8BBD9,#FBDCEC 55%,#E8DFF7)";
        String fg = night ? "#FCE4F1" : "#3B174F";
        return "<html><head><meta name=viewport content='width=device-width,initial-scale=1'>"
            + "<style>body{" + fontCss()
            + "background:" + bg + ";color:" + fg
            + ";text-align:center;padding:48px 24px;min-height:100vh;margin:0}"
            + "</style></head><body>"
            + "<h1>🔞 Blocked</h1><p>Adult content filter is ON.</p><p>"
            + android.text.TextUtils.htmlEncode(url) + "</p>"
            + "<p>Turn it off in the ⚙️ settings menu → 🔞 Block adult content.</p></body></html>";
    }

    // ---------- Homepage & shortcuts ----------
    // Custom homepage URL (empty = built-in DexBrowser shortcut home).
    // Stored in prefs, so settings backup export/import covers it.
    private String homepageUrl() { return prefs.getString("homepage_url", "").trim(); }
    private void goHome() {
        String h = homepageUrl();
        load(h.isEmpty() ? HOME : h);
    }
    private String homepageLabel() {
        String h = homepageUrl();
        if (h.isEmpty()) return "Default";
        String host = Uri.parse(h).getHost();
        return host == null || host.isEmpty() ? h : host;
    }
    // Accept "example.com" as well as a full URL; "" if not usable.
    private String normalizeUrl(String input) {
        String q = input == null ? "" : input.trim();
        if (q.isEmpty() || q.contains(" ") || !q.contains(".")) return "";
        if (!q.startsWith("http://") && !q.startsWith("https://")) q = "https://" + q;
        String host = Uri.parse(q).getHost();
        return host == null || host.isEmpty() ? "" : q;
    }

    // Chrome-style site security panel: tap 🔒 in the address bar.
    private void showSiteInfo() {
        String u = web().getUrl();
        if (u == null || u.startsWith("dex://")) { toast("Open a website first"); return; }
        Uri uri = Uri.parse(u);
        String host = uri.getHost() == null ? u : uri.getHost();
        boolean secure = "https".equalsIgnoreCase(uri.getScheme());
        String origin = uri.getScheme() + "://" + host;
        String[] options = {
            (secure ? "🔒 Connection is secure (HTTPS)" : "⚠️ Not secure (HTTP)"),
            "🧹 Clear cache for this site",
            "🗑️ Clear site data (cookies & storage)",
            "↻ Reload page"};
        dialog().setTitle(host).setIcon(R.drawable.ic_menu_privacy)
            .setAdapter(cLightAdapter(options), (d, i) -> {
                if (i == 1) { web().clearCache(true); toast("🧹 Cache cleared for " + host); web().reload(); }
                else if (i == 2) {
                    android.webkit.WebStorage.getInstance().deleteOrigin(origin);
                    android.webkit.CookieManager cm = activeCookieManager();
                    String cookies = cm.getCookie(u);
                    if (cookies != null) {
                        for (String c : cookies.split(";")) {
                            String name = c.split("=")[0].trim();
                            cm.setCookie(u, name + "=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/");
                        }
                        cm.flush();
                    }
                    web().clearCache(true);
                    toast("🗑️ Site data cleared for " + host);
                    web().reload();
                } else if (i == 3) web().reload();
            })
            .setNegativeButton("Close", null).show();
    }

    private void showHomepageDialog() {
        String cur = homepageUrl();
        String[] options = {
            "✏️ Set custom homepage" + (cur.isEmpty() ? "" : "\nNow: " + cur),
            "📌 Use current page as homepage",
            "🏠 Reset to DexBrowser home (shortcuts)",
            "＋ Add shortcut to home grid",
            "🗑️ Remove a custom shortcut"};
        dialog().setTitle("Homepage").setIcon(R.drawable.ic_menu_homepage)
            .setAdapter(cLightAdapter(options), (d, i) -> {
                if (i == 0) showSetHomepage();
                else if (i == 1) {
                    String u = web().getUrl();
                    if (u == null || u.startsWith("dex://")) toast("Open a website first");
                    else { prefs.edit().putString("homepage_url", u).apply();
                           toast("🏠 Homepage set: " + homepageLabel()); }
                } else if (i == 2) {
                    prefs.edit().remove("homepage_url").apply();
                    toast("🏠 Homepage reset to DexBrowser home"); goHome();
                } else if (i == 3) showAddShortcut();
                else showRemoveShortcut();
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void showSetHomepage() {
        EditText in = new EditText(this);
        styleInput(in);
        in.setHint("example.com or https://example.com");
        in.setText(homepageUrl());
        in.setSingleLine(true);
        dialog().setTitle("🏠 Custom homepage")
            .setMessage("The ⌂ home button will open this website.\n"
                + "Leave empty for the DexBrowser shortcut home.")
            .setView(in)
            .setPositiveButton("Save", (d, i) -> {
                String raw = in.getText().toString().trim();
                if (raw.isEmpty()) {
                    prefs.edit().remove("homepage_url").apply();
                    toast("🏠 Homepage reset to DexBrowser home"); goHome(); return;
                }
                String url = normalizeUrl(raw);
                if (url.isEmpty()) { toast("Enter a valid website, e.g. example.com"); return; }
                prefs.edit().putString("homepage_url", url).apply();
                toast("🏠 Homepage set: " + homepageLabel()); goHome();
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void showAddShortcut() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        EditText nameIn = new EditText(this);
        styleInput(nameIn);
        nameIn.setHint("Name (e.g. My Site)"); nameIn.setSingleLine(true);
        EditText urlIn = new EditText(this);
        styleInput(urlIn);
        urlIn.setHint("example.com"); urlIn.setSingleLine(true);
        box.addView(nameIn); box.addView(urlIn);
        dialog().setTitle("＋ Add shortcut")
            .setMessage("Its original site icon (favicon) is loaded automatically.")
            .setView(box)
            .setPositiveButton("Add", (d, i) -> {
                String url = normalizeUrl(urlIn.getText().toString());
                if (url.isEmpty()) { toast("Enter a valid website, e.g. example.com"); return; }
                String name = nameIn.getText().toString().replace("\n", " ")
                        .replace("\t", " ").trim();
                if (name.isEmpty()) {
                    String host = Uri.parse(url).getHost();
                    name = host == null ? url : host;
                }
                List<String[]> list = readList("shortcuts");
                list.add(new String[]{name, url});
                writeList("shortcuts", list);
                toast("＋ Shortcut added: " + name);
                String u = web().getUrl();
                if (u != null && u.startsWith("dex://home")) web().reload();
                else load(HOME);
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void showRemoveShortcut() {
        List<String[]> list = readList("shortcuts");
        if (list.isEmpty()) { toast("No custom shortcuts yet"); return; }
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i)[0] + "\n" + list.get(i)[1];
        dialog().setTitle("🗑️ Remove shortcut")
            .setAdapter(cLightAdapter(names), (d, i) -> {
                String removed = list.remove(i)[0];
                writeList("shortcuts", list);
                toast("Removed: " + removed);
                String u = web().getUrl();
                if (u != null && u.startsWith("dex://home")) web().reload();
            })
            .setNegativeButton("Cancel", null).show();
    }

    // Fetch Google News RSS natively (called on WebView's background thread)
    // and hand the XML to the homepage JS fetch with a CORS header, since
    // news.google.com itself sends none. Only the fixed RSS prefix is
    // intercepted, and the body is capped so a bad response can't balloon.
    private WebResourceResponse newsRssResponse(String url) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Access-Control-Allow-Origin", "*");
        headers.put("Cache-Control", "no-store");
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36");
            c.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml");
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 2_000_000) break;
                }
            }
            return new WebResourceResponse("application/xml", "utf-8", 200, "OK",
                    headers, new ByteArrayInputStream(out.toByteArray()));
        } catch (Exception e) {
            // 502 lets the homepage JS try its fallback edition, then show
            // a tap-to-retry card instead of a blank space.
            return new WebResourceResponse("text/plain", "utf-8", 502, "Bad Gateway",
                    headers, new ByteArrayInputStream(new byte[0]));
        }
    }

    private WebResourceResponse homeResponse() {
        String bg = night
            ? "linear-gradient(180deg,#1B0F26,#2A1238 55%,#170D24)"
            : "linear-gradient(180deg,#F8BBD9,#FBDCEC 55%,#E8DFF7)";
        String fg = night ? "#FCE4F1" : "#3B174F";
        String muted = night ? "#D8B4E2" : "#7A4A8C";
        String card = night ? "rgba(58,29,82,.72)" : "rgba(255,255,255,.62)";
        String tile = night
            ? "linear-gradient(145deg,#AD1457,#6A1B9A)"
            : "linear-gradient(145deg,#F48FB1,#CE93D8)";
        List<String[]> sites = new ArrayList<>(Arrays.asList(
            new String[]{"Google","https://www.google.com"},
            new String[]{"YouTube","https://m.youtube.com"},
            new String[]{"Telegram","https://web.telegram.org"},
            new String[]{"GitHub","https://github.com"},
            new String[]{"X","https://x.com"},
            new String[]{"Facebook","https://m.facebook.com"},
            new String[]{"Binance","https://www.binance.com"},
            new String[]{"Wikipedia","https://en.wikipedia.org"}));
        sites.addAll(readList("shortcuts")); // user's own shortcuts
        StringBuilder sb = new StringBuilder("<html><head><meta name=viewport content='width=device-width,initial-scale=1'>")
            .append("<style>*{box-sizing:border-box}body{").append(fontCss()).append("background:")
            .append(bg).append(";color:").append(fg)
            .append(";text-align:center;padding:28px 20px 90px;margin:0;min-height:100vh}")
            .append(".logoWrap{width:92px;height:92px;margin:0 auto;position:relative;")
            .append("border-radius:26px;overflow:hidden;")
            .append("border:2px solid rgba(255,255,255,.85);")
            .append("box-shadow:0 14px 34px rgba(173,20,87,.28)}")
            .append(".logo,.logoVid{position:absolute;inset:0;width:100%;height:100%;")
            .append("object-fit:cover;display:block}")
            .append(".logoVid{opacity:0;transition:opacity .45s ease;pointer-events:none}")
            .append(".logoLink{display:block;width:92px;margin:0 auto;background:none;")
            .append("border:none;padding:0;box-shadow:none;border-radius:26px}")
            .append("h1{font-size:38px;margin:10px 0 2px;letter-spacing:.5px}")
            .append(".sub{margin:0 0 14px;font-size:18px;font-weight:bold;min-height:24px;")
            .append("transition:opacity .45s ease,color .45s ease}")
            .append(".profile{display:inline-block;background:").append(card)
            .append(";border:1px solid rgba(255,255,255,.75);border-radius:999px;")
            .append("padding:7px 18px;box-shadow:0 8px 24px rgba(173,20,87,.18);font-size:15px}")
            .append(".g{display:grid;grid-template-columns:repeat(4,1fr);gap:16px 12px;margin-top:28px}")
            .append("a{color:#3B174F")
            .append(";text-decoration:none;font-size:13.5px;word-break:break-word;")
            .append("background:#C8E6C9")
            .append(";border:1px solid rgba(255,255,255,.7);border-radius:22px;")
            .append("padding:14px 4px 11px;box-shadow:0 10px 26px rgba(122,74,140,.16)}")
            .append(".g a:nth-child(3n+2){background:#C5CAE9}")
            .append(".g a:nth-child(3n){background:#F8BBD9}")
            .append(".news a:nth-child(3n+2){background:#C5CAE9}")
            .append(".news a:nth-child(3n){background:#F8BBD9}")
            .append("a:active{transform:scale(.96)}")
            .append(".i{width:54px;height:54px;line-height:54px;margin:0 auto 7px;border-radius:18px;background:")
            .append(tile).append(";color:#fff;font-size:23px;font-weight:bold;overflow:hidden;")
            .append("box-shadow:inset 0 1px 0 rgba(255,255,255,.65)}")
            .append(".i img{width:42px;height:42px;margin-top:6px;border-radius:10px}")
            .append(".news{margin-top:32px;text-align:left}")
            .append(".news-h{font-size:19px;font-weight:bold;margin:0 2px 12px}")
            .append(".news-h span{font-size:12.5px;font-weight:normal;color:").append(muted).append("}")
            .append(".news a{display:block;text-align:left;font-size:15px;line-height:1.4;")
            .append("padding:14px 16px;margin:0 0 10px;border-radius:18px}")
            .append(".news .t{font-weight:bold}")
            .append(".news .m{margin-top:6px;font-size:12.5px;color:#7A4A8C}")
            .append(".news-msg{background:").append(card)
            .append(";border:1px solid rgba(255,255,255,.7);border-radius:18px;")
            .append("padding:18px 16px;text-align:center;font-size:14px;color:").append(muted).append("}")
            .append("@keyframes dexPulse{0%{transform:scale(1) translateY(2px);opacity:.82}")
            .append("100%{transform:scale(1.1) translateY(-3px);opacity:1}}")
            .append("@keyframes dexFloat{0%{transform:translateY(3px) scale(1)}")
            .append("100%{transform:translateY(-4px) scale(1.04)}}")
            .append(".i{animation:dexPulse 1.15s ease-in-out infinite alternate}")
            .append(".g a:nth-child(2) .i{animation-delay:.14s}")
            .append(".g a:nth-child(3) .i{animation-delay:.28s}")
            .append(".g a:nth-child(4) .i{animation-delay:.42s}")
            .append(".g a:nth-child(5) .i{animation-delay:.56s}")
            .append(".g a:nth-child(6) .i{animation-delay:.7s}")
            .append(".g a:nth-child(7) .i{animation-delay:.84s}")
            .append(".g a:nth-child(8) .i{animation-delay:.98s}")
            .append(".g a:nth-child(9) .i{animation-delay:1.12s}")
            .append(".logoWrap{animation:dexFloat 1.6s ease-in-out infinite alternate}")
            .append(".profile{animation:dexFloat 1.9s ease-in-out infinite alternate}")
            .append(".news-msg button{animation:dexPulse 1.2s ease-in-out infinite alternate}")
            .append("@media (prefers-reduced-motion:reduce){.i,.logoWrap,.profile,.news-msg button{animation:none}}")
            .append(".news-msg button{margin-top:10px;border:1px solid rgba(255,255,255,.7);border-radius:999px;cursor:pointer;")
            .append("padding:8px 22px;font-size:14px;font-weight:bold;color:#3B174F;")
            .append("background:#C8E6C9}")
            .append("</style></head><body>")
            // Frog-drive loop in the logo area: streamed from the hosted
            // low-quality file (not in the APK), muted autoplay + loop,
            // restarts after ~22s. Embedded logo underneath shows while
            // loading and stays as the offline/error fallback.
            // Tapping the logo/icon opens the DexBrowser website.
            .append("<a class=logoLink href='https://dexterbots.eu.cc/dex-browser/' ")
            .append("aria-label='DexBrowser website'><div class=logoWrap>")
            .append("<img class=logo src='").append(LOGO_DATA_URI)
            .append("' alt='DexBrowser logo'>")
            .append("<video class=logoVid autoplay muted loop playsinline ")
            .append("preload=auto poster='").append(LOGO_DATA_URI).append("' ")
            .append("oncanplay=\"this.style.opacity=1;this.play().catch(function(){})\" ")
            .append("onerror=\"this.style.display='none'\">")
            .append("<source src='").append(FROG_VIDEO_URL)
            .append("' type='video/mp4'></video></div></a>")
            .append("<script>document.addEventListener('visibilitychange',function(){")
            .append("var v=document.querySelector('.logoVid');if(!v)return;")
            .append("if(document.hidden)v.pause();")
            .append("else v.play().catch(function(){});});</script>")
            .append("<h1>DexBrowser</h1><p class=sub id=tag style='color:#E91E63'>Built alone. Rising daily.</p>")
            .append("<script>var L=['Built alone. Rising daily.','No job. Just systems.',")
            .append("'Small start. Orbit dreams.','They doubted. I built.'],")
            .append("C=['#E91E63','#8E24AA','#FB8C00','#00897B','#1E88E5','#43A047',")
            .append("'#D81B60','#5E35B1','#00ACC1','#F4511E','#3949AB','#7CB342',")
            .append("'#AD1457','#00838F'],i=0,p=0,e=document.getElementById('tag');")
            .append("function pick(){var n;do{n=Math.floor(Math.random()*C.length);}while(n===p);")
            .append("p=n;return C[n];}")
            .append("setInterval(function(){e.style.opacity=0;setTimeout(function(){")
            .append("i=(i+1)%4;e.textContent=L[i];e.style.color=pick();e.style.opacity=1;},450);},2500);</script>")
            .append("<div class=profile>👤 ")
            .append(TextUtils.htmlEncode(activeProfileLabel())).append("</div><div class=g>");
        for (String[] site : sites) {
            String name = site[0], url = site[1];
            String host = Uri.parse(url).getHost();
            // Original site icon (favicon); letter tile stays as offline fallback.
            String icon = host == null || host.isEmpty() ? ""
                : "https://www.google.com/s2/favicons?domain=" + host + "&sz=128";
            String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
            if (!letter.matches("[A-Z0-9]")) letter = "?"; // safe inside onerror JS
            sb.append("<a href='").append(TextUtils.htmlEncode(url)).append("'><div class=i>");
            if (!icon.isEmpty())
                sb.append("<img src='").append(icon)
                  .append("' alt='' onerror=\"this.parentNode.textContent='")
                  .append(letter).append("'\">");
            else sb.append(letter);
            sb.append("</div>").append(TextUtils.htmlEncode(name)).append("</a>");
        }
        sb.append("<a href='dex://add-shortcut'><div class=i>＋</div>Add</a>");
        sb.append("</div>");
        if (newsFeed) {
            // News cards fill the space below the shortcuts. JS fetches the
            // Google News RSS (intercepted natively for CORS, see
            // newsRssResponse), parses the XML and builds headline cards;
            // tapping a card opens the story. Crypto query: cryptocurrency OR Bitcoin OR BNB OR Binance;
            // trusted sources only (no random third-party).
            sb.append("<div class=news><div class=news-h>📰 Crypto & BTC ")
              .append("<span>· Trusted sources</span></div>")
              .append("<div id=newsList><div class=news-msg>Loading crypto news…</div></div></div>")
              .append("<script>(function(){")
              .append("var list=document.getElementById('newsList');")
              .append("var Q='CZ+OR+%22Elon+Musk%22+crypto+OR+Vitalik+OR+Saylor+OR+Bitcoin+OR+BTC+OR+BNB+OR+Binance+-%22Bill+Gates%22';")
              .append("var FEEDS=['https://news.google.com/rss/search?q='+Q+'&hl=en-US&gl=US&ceid=US:en',")
              .append("'https://news.google.com/rss/search?q='+Q+'&hl=en-BD&gl=BD&ceid=BD:en'];")
              .append("var TRUSTED=['coindesk','cointelegraph','reuters','bloomberg','cnbc','forbes','decrypt','the block'];")
              .append("function trusted(src,url){var s=(src+' '+url).toLowerCase();")
              .append("for(var k=0;k<TRUSTED.length;k++)if(s.indexOf(TRUSTED[k])>=0)return true;return false;}")
              .append("function ago(d){var s=(Date.now()-d.getTime())/1000;if(!(s>=0))return '';")
              .append("if(s<3600)return Math.max(1,Math.floor(s/60))+'m ago';")
              .append("if(s<86400)return Math.floor(s/3600)+'h ago';")
              .append("return Math.floor(s/86400)+'d ago';}")
              .append("function txt(el,tag){var n=el.getElementsByTagName(tag)[0];")
              .append("return n?n.textContent.trim():'';}")
              .append("function render(xml){")
              .append("var doc=new DOMParser().parseFromString(xml,'text/xml');")
              .append("var items=doc.getElementsByTagName('item');")
              .append("if(!items.length)throw new Error('empty');")
              .append("list.innerHTML='';var shown=0;")
              .append("for(var i=0;i<items.length&&shown<12;i++){var it=items[i],title=txt(it,'title'),")
              .append("link=txt(it,'link'),src=txt(it,'source'),date=txt(it,'pubDate');")
              .append("var sn=it.getElementsByTagName('source')[0];")
              .append("var surl=sn?sn.getAttribute('url')||'':'';")
              .append("if(!title||link.indexOf('https://')!==0)continue;")
              .append("if(!trusted(src,surl))continue;")
              .append("if((title+' '+src).toLowerCase().indexOf('bill gates')>=0)continue;")
              .append("if(src&&title.slice(-(src.length+3))===' - '+src)")
              .append("title=title.slice(0,-(src.length+3));")
              .append("var a=document.createElement('a');a.href=link;")
              .append("var t=document.createElement('div');t.className='t';")
              .append("t.textContent=title;a.appendChild(t);")
              .append("var when=date?ago(new Date(date)):'';")
              .append("var meta=[src,when].filter(Boolean).join(' · ');")
              .append("if(meta){var m=document.createElement('div');m.className='m';")
              .append("m.textContent=meta;a.appendChild(m);}")
              .append("list.appendChild(a);shown++;}")
              .append("if(!list.children.length)throw new Error('empty');}")
              .append("function fail(){list.innerHTML='';")
              .append("var d=document.createElement('div');d.className='news-msg';")
              .append("d.textContent='Could not load crypto news. Check your connection.';")
              .append("var b=document.createElement('button');b.textContent='Retry';")
              .append("b.onclick=function(){load(0);};")
              .append("d.appendChild(document.createElement('br'));d.appendChild(b);")
              .append("list.appendChild(d);}")
              .append("function load(i){")
              .append("if(i===0)list.innerHTML='<div class=news-msg>Loading crypto news…</div>';")
              .append("if(i>=FEEDS.length){fail();return;}")
              .append("fetch(FEEDS[i]).then(function(r){if(!r.ok)throw new Error(r.status);")
              .append("return r.text();}).then(render).catch(function(){load(i+1);});}")
              .append("load(0);})();</script>");
        }
        sb.append("</body></html>");
        return new WebResourceResponse("text/html", "utf-8",
                new ByteArrayInputStream(sb.toString().getBytes()));
    }

    // File Transfer: native in-app screen, never a website tab.
    private void openTransfer() {
        startActivity(new android.content.Intent(this, TransferActivity.class));
    }

    private void newTab(String url) {
        WebView w = makeWebView();
        tabs.add(w);
        current = tabs.size() - 1;
        showCurrent();
        load(url);
    }

    private void showCurrent() {
        hideFullscreenView();
        setTopBarShown(true, false);
        container.removeAllViews();
        container.addView(web(), new FrameLayout.LayoutParams(-1, -1));
        updateTabButton();
        urlBar.clearFocus();
        syncUrlBar(web(), web().getUrl());
    }

    private void load(String url) { web().loadUrl(url); }

    private void loadInput(String input) {
        hideSuggestions();
        String q = input.trim();
        if (q.isEmpty()) return;
        if (!q.contains(" ") && q.contains(".")) {
            load(q.startsWith("http") ? q : "https://" + q);
        } else {
            String enc;
            try { enc = URLEncoder.encode(q, "UTF-8"); }
            catch (Exception e) { enc = q; }
            load(searchEngineTemplate().replace("%s", enc));
        }
    }

    private class BlobBridge {
        // The WebView this bridge belongs to. A blob token is only
        // accepted back from the tab it was issued to, so another tab
        // (or a frame in one) cannot spend it. Remaining limit: the
        // token travels through page JavaScript, so a script in that
        // same page that hooks DexBlobBridge.save could capture it;
        // the one-time use and 120s expiry keep that window small.
        private final WeakReference<WebView> owner;
        BlobBridge(WebView owner) { this.owner = new WeakReference<>(owner); }

        @JavascriptInterface public void save(String token, String base64) {
            runOnUiThread(() -> {
                WebView source = blobSource == null ? null : blobSource.get();
                if (token == null || !token.equals(blobToken)
                        || System.currentTimeMillis() - blobTokenAt > 120000
                        || source == null || owner.get() != source) return;
                blobToken = null;
                blobSource = null;
                // Reject oversized payloads before decoding: 50 MB of
                // bytes is ~67 MB of base64, so anything past ~70 MB of
                // text can never pass the decoded-size limit below.
                if (base64 == null || base64.length() > 70 * 1024 * 1024) {
                    toast("Download too large"); return;
                }
                try {
                    byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                    if (bytes.length > 50 * 1024 * 1024) { toast("Download too large"); return; }
                    saveBytesToDownloads(bytes, blobName, blobMime);
                } catch (Exception e) { toast("Download failed"); }
            });
        }
    }
    private String safeFileName(String name) {
        if (name == null) name = "";
        name = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (name.isEmpty() || name.startsWith(".")) {
            // No usable base name (empty, ".", "..", hidden file):
            // fall back to "download", keeping a plain extension.
            int dot = name.lastIndexOf('.');
            String ext = dot >= 0 && dot < name.length() - 1
                    && name.substring(dot + 1).matches("[A-Za-z0-9]+")
                    ? name.substring(dot) : "";
            name = "download" + ext;
        }
        return name;
    }
    // First free "name.ext" / "name (1).ext" / "name (2).ext" in dir,
    // so an API 24-28 save never truncates an existing download.
    private File uniqueDownloadFile(File dir, String name) {
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        File file = new File(dir, name);
        for (int i = 1; file.exists(); i++)
            file = new File(dir, base + " (" + i + ")" + ext);
        return file;
    }
    private void saveBytesToDownloads(byte[] bytes, String name, String mime) {
        name = safeFileName(name);
        try {
            String location;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
                if (!TextUtils.isEmpty(mime)) cv.put(MediaStore.Downloads.MIME_TYPE, mime);
                Uri uri = getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) throw new IOException("no uri");
                try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                    out.write(bytes);
                }
                location = uri.toString();
                // MediaStore may have renamed on a name clash; record
                // the name it actually saved under.
                try (Cursor c = getContentResolver().query(uri,
                        new String[]{MediaStore.Downloads.DISPLAY_NAME},
                        null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        String saved = c.getString(0);
                        if (!TextUtils.isEmpty(saved)) name = saved;
                    }
                } catch (Exception ignored) {}
            } else {
                File dir = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS);
                dir.mkdirs();
                File file = uniqueDownloadFile(dir, name);
                name = file.getName();
                try (OutputStream out = new FileOutputStream(file)) {
                    out.write(bytes);
                }
                location = file.getAbsolutePath();
                // Index it so the downloads list can open it through
                // MediaStore (a raw file:// Uri is blocked on API 24+).
                MediaScannerConnection.scanFile(this,
                        new String[]{location},
                        TextUtils.isEmpty(mime) ? null : new String[]{mime}, null);
            }
            recordDownload(-1, name, "", mime, "Complete", location, bytes.length);
            toast("Downloaded " + name);
        } catch (Exception e) { toast("Download failed"); }
    }
    // Raw bytes of a non-base64 data: payload. Percent-decodes %XX to
    // single bytes; '+' stays '+' (unlike form decoding), and any raw
    // non-ASCII characters are taken as UTF-8.
    private byte[] percentDecodeToBytes(String s) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(s.length());
        for (int i = 0; i < s.length();) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                int hi = Character.digit(s.charAt(i + 1), 16);
                int lo = Character.digit(s.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    out.write((hi << 4) | lo);
                    i += 3;
                    continue;
                }
            }
            int cp = s.codePointAt(i);
            if (cp < 128) out.write(cp);
            else {
                byte[] b = new String(Character.toChars(cp))
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                out.write(b, 0, b.length);
            }
            i += Character.charCount(cp);
        }
        return out.toByteArray();
    }
    private void download(WebView source, String url, String ua, String cd, String mime) {
        if (url == null) return;
        String name = safeFileName(URLUtil.guessFileName(url, cd, mime));
        if (Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
            pendingDownloadUrl = url; pendingDownloadUa = ua;
            pendingDownloadCd = cd; pendingDownloadMime = mime;
            pendingDownloadSource = source == null ? null
                    : new WeakReference<>(source);
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_STORAGE);
            return;
        }
        if (url.startsWith("data:")) {
            try {
                int comma = url.indexOf(',');
                String meta = url.substring(0, comma);
                byte[] bytes = meta.contains(";base64")
                        ? Base64.decode(url.substring(comma + 1), Base64.DEFAULT)
                        : percentDecodeToBytes(url.substring(comma + 1));
                saveBytesToDownloads(bytes, name, mime);
            } catch (Exception e) { toast("Download failed"); }
            return;
        }
        if (url.startsWith("blob:")) {
            if (source == null) { toast("Download failed"); return; }
            blobToken = java.util.UUID.randomUUID().toString();
            blobTokenAt = System.currentTimeMillis();
            blobSource = new WeakReference<>(source);
            blobName = name; blobMime = mime;
            String js = "fetch(" + JSONObject.quote(url) + ").then(r=>r.blob())"
                + ".then(b=>{if(b.size>52428800)throw 0;return b.arrayBuffer();})"
                + ".then(buf=>{var u=new Uint8Array(buf),s='';"
                + "for(var i=0;i<u.length;i+=8192)s+=String.fromCharCode.apply(null,u.subarray(i,i+8192));"
                + "DexBlobBridge.save(" + JSONObject.quote(blobToken) + ",btoa(s));})"
                + ".catch(()=>{});";
            source.evaluateJavascript(js, null);
            toast("Downloading " + name);
            return;
        }
        try {
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            String cookie = activeCookieManager().getCookie(url);
            if (!TextUtils.isEmpty(cookie)) r.addRequestHeader("Cookie", cookie);
            if (!TextUtils.isEmpty(ua)) r.addRequestHeader("User-Agent", ua);
            r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            r.setTitle(name);
            if (!TextUtils.isEmpty(mime)) r.setMimeType(mime);
            long id = ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
            recordDownload(id, name, url, mime);
            toast("Downloading " + name);
        } catch (Exception e) { toast("Download failed"); }
    }

    // ---------- Downloads list (menu -> Downloads) ----------
    // Every browser download is tracked in prefs (name/url/date/status +
    // DownloadManager id); opening the list refreshes each status live
    // from DownloadManager and persists it back.
    private JSONArray readDownloads() {
        try {
            String raw = prefs.getString("downloads_json", "");
            if (!raw.isEmpty()) return new JSONArray(raw);
        } catch (Exception ignored) {}
        return new JSONArray();
    }

    private void recordDownload(long id, String name, String url, String mime) {
        recordDownload(id, name, url, mime, "Downloading", "", -1);
    }

    // Blob/data downloads have no DownloadManager id (-1); they are
    // already saved when recorded, so they carry status "Complete"
    // and the saved location (MediaStore Uri on API 29+, file path
    // on API 24-28) for the downloads list to open.
    private void recordDownload(long id, String name, String url, String mime,
            String status, String location, long size) {
        try {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name == null ? "download" : name);
            o.put("url", url == null ? "" : url);
            o.put("mime", mime == null ? "" : mime);
            o.put("date", System.currentTimeMillis());
            o.put("status", status);
            if (!TextUtils.isEmpty(location)) o.put("location", location);
            if (size >= 0) o.put("size", size);
            JSONArray old = readDownloads();
            JSONArray out = new JSONArray();
            out.put(o);
            for (int i = 0; i < old.length() && out.length() < 100; i++)
                out.put(old.get(i));
            prefs.edit().putString("downloads_json", out.toString()).apply();
        } catch (Exception ignored) {}
    }

    private String downloadStatusLabel(int status, long done, long total) {
        switch (status) {
            case DownloadManager.STATUS_PENDING: return "Pending";
            case DownloadManager.STATUS_RUNNING:
                return total > 0
                    ? "Downloading " + (done * 100 / total) + "%"
                    : "Downloading";
            case DownloadManager.STATUS_PAUSED: return "Paused";
            case DownloadManager.STATUS_SUCCESSFUL: return "Complete";
            case DownloadManager.STATUS_FAILED: return "Failed";
            default: return "Unknown";
        }
    }

    private String formatBytes(long bytes) {
        if (bytes < 0) return "";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024)
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024)
            return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        return String.format(Locale.US, "%.2f GB", bytes / 1073741824.0);
    }

    private void showDownloads() {
        JSONArray list = readDownloads();
        if (list.length() == 0) {
            dialog().setTitle("Downloads").setIcon(R.drawable.ic_menu_import)
                .setMessage("No downloads yet.\n\nFiles you download in "
                    + "DexBrowser will appear here.")
                .setNegativeButton("Close", null).show();
            return;
        }
        DownloadManager dm =
            (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        final List<JSONObject> entries = new ArrayList<>();
        String[] rows = new String[list.length()];
        SimpleDateFormat fmt =
            new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US);
        boolean changed = false;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) o = new JSONObject();
            entries.add(o);
            String status = o.optString("status", "Unknown");
            long total = o.optLong("size", -1);
            long downloadId = o.optLong("id", -1);
            if (downloadId < 0) {
                // Blob/data download: saved before it was recorded, so
                // it is complete. Older records were stored as
                // "Downloading" (later shown "Unknown") with no
                // location; normalise them the same way.
                if (!"Failed".equals(status)) status = "Complete";
            }
            Cursor c = null;
            try {
                if (downloadId >= 0) c = dm.query(new DownloadManager.Query()
                    .setFilterById(downloadId));
                if (c != null && c.moveToFirst()) {
                    int st = c.getInt(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_STATUS));
                    long doneBytes = c.getLong(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    total = c.getLong(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    status = downloadStatusLabel(st, doneBytes, total);
                    String mt = c.getString(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_MEDIA_TYPE));
                    if (!TextUtils.isEmpty(mt)) o.put("mime", mt);
                    if (total > 0) o.put("size", total);
                    changed = true;
                } else if (status.startsWith("Downloading")
                        || "Pending".equals(status)
                        || "Paused".equals(status)) {
                    status = "Unknown";
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.close();
            }
            if (!status.equals(o.optString("status", ""))) {
                try { o.put("status", status); } catch (Exception ignored) {}
                changed = true;
            }
            String icon = "Complete".equals(status) ? "\u2705 "
                : "Failed".equals(status) ? "\u274c " : "\u2b07\ufe0f ";
            StringBuilder row = new StringBuilder();
            row.append(icon).append(o.optString("name", "download"));
            row.append("\n").append(status);
            long date = o.optLong("date", 0);
            if (date > 0) row.append(" \u00b7 ").append(fmt.format(new Date(date)));
            String size = formatBytes(total);
            if (!size.isEmpty()) row.append(" \u00b7 ").append(size);
            String url = o.optString("url", "");
            if (!url.isEmpty()) row.append("\n").append(url);
            rows[i] = row.toString();
        }
        if (changed)
            prefs.edit().putString("downloads_json", list.toString()).apply();
        dialog().setTitle("Downloads").setIcon(R.drawable.ic_menu_import)
            .setAdapter(cLightAdapter(rows), (d, i) -> openDownload(entries.get(i)))
            .setNeutralButton("Clear list", (d, i) ->
                dialog().setTitle("Clear download list?")
                    .setMessage("This only clears the list in DexBrowser. "
                        + "Downloaded files stay in your Downloads folder.")
                    .setPositiveButton("Clear list", (d2, i2) -> {
                        prefs.edit().remove("downloads_json").apply();
                        toast("Download list cleared");
                    })
                    .setNegativeButton("Cancel", null).show())
            .setNegativeButton("Close", null).show();
    }

    private void openDownload(JSONObject o) {
        String status = o.optString("status", "");
        long id = o.optLong("id", -1);
        if ("Failed".equals(status)) {
            String url = o.optString("url", "");
            if (!url.isEmpty()) {
                toast("Retrying download\u2026");
                download(null, url, null, null, o.optString("mime", ""));
            } else toast("Download failed");
            return;
        }
        // Blob/data records (no DownloadManager id) were saved before
        // being recorded; older ones may still say "Downloading".
        if (id < 0 && !"Failed".equals(status)) status = "Complete";
        if (!"Complete".equals(status)) {
            toast(status.isEmpty() ? "Download not finished yet"
                : status + " \u2014 not finished yet");
            return;
        }
        String location = o.optString("location", "");
        if (!location.isEmpty()) {
            // Blob/data download: open the saved location (MediaStore
            // Uri on API 29+, file path on API 24-28), not a
            // DownloadManager id it never had.
            if (location.startsWith("content://"))
                launchDownloadView(Uri.parse(location), o);
            else openDownloadPath(location, o);
            return;
        }
        if (id >= 0) {
            try {
                DownloadManager dm =
                    (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                Uri uri = dm.getUriForDownloadedFile(id);
                if (uri == null) { toast("File not found"); return; }
                launchDownloadView(uri, o);
            } catch (Exception e) {
                toast("Could not open file");
            }
            return;
        }
        // Legacy blob/data record with no stored location: find the
        // file by name in Downloads.
        if (Build.VERSION.SDK_INT >= 29) {
            Uri uri = legacyDownloadUri(o.optString("name", "download"));
            if (uri == null) toast("File not found");
            else launchDownloadView(uri, o);
        } else {
            File dir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS);
            openDownloadPath(new File(dir,
                    o.optString("name", "download")).getAbsolutePath(), o);
        }
    }

    private void launchDownloadView(Uri uri, JSONObject o) {
        try {
            String mime = o.optString("mime", "");
            if (TextUtils.isEmpty(mime)) mime = "*/*";
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(
                o.optString("name", "download"), uri));
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            toast("No app found to open this file");
        } catch (Exception e) {
            toast("Could not open file");
        }
    }

    // Open a saved file path (API 24-28) through MediaStore; a raw
    // file:// Uri would be blocked. Scans first if not indexed yet.
    private void openDownloadPath(String path, JSONObject o) {
        Uri uri = mediaStoreUriForPath(path);
        if (uri != null) { launchDownloadView(uri, o); return; }
        if (!new File(path).exists()) { toast("File not found"); return; }
        String mime = o.optString("mime", "");
        MediaScannerConnection.scanFile(this, new String[]{path},
                TextUtils.isEmpty(mime) ? null : new String[]{mime},
                (p, scanned) -> runOnUiThread(() -> {
                    if (scanned != null) launchDownloadView(scanned, o);
                    else toast("Could not open file");
                }));
    }

    private Uri mediaStoreUriForPath(String path) {
        Uri files = MediaStore.Files.getContentUri("external");
        try (Cursor c = getContentResolver().query(files,
                new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.DATA + "=?",
                new String[]{path}, null)) {
            if (c != null && c.moveToFirst())
                return ContentUris.withAppendedId(files, c.getLong(0));
        } catch (Exception ignored) {}
        return null;
    }

    // Newest Downloads entry with this display name (API 29+), for
    // legacy blob/data records saved without a location.
    private Uri legacyDownloadUri(String name) {
        try (Cursor c = getContentResolver().query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Downloads._ID},
                MediaStore.Downloads.DISPLAY_NAME + "=?",
                new String[]{name},
                MediaStore.Downloads.DATE_ADDED + " DESC")) {
            if (c != null && c.moveToFirst())
                return ContentUris.withAppendedId(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0));
        } catch (Exception ignored) {}
        return null;
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    private List<String[]> readList(String key) {
        List<String[]> out = new ArrayList<>();
        String raw = prefs.getString(key, "");
        if (!raw.isEmpty()) for (String line : raw.split("\n")) {
            String[] p = line.split("\t", 2); if (p.length == 2) out.add(p);
        }
        return out;
    }
    private void writeList(String key, List<String[]> list) {
        StringBuilder sb = new StringBuilder();
        for (String[] p : list) sb.append(p[0].replace("\n"," ")).append("\t").append(p[1]).append("\n");
        prefs.edit().putString(key, sb.toString()).apply();
    }
    private void addHistory(String title, String url) {
        List<String[]> h = readList("history");
        h.removeIf(p -> p[1].equals(url));
        h.add(0, new String[]{TextUtils.isEmpty(title) ? url : title, url});
        while (h.size() > 200) h.remove(h.size() - 1);
        writeList("history", h);
    }

    private void showList(String key, String title) {
        List<String[]> list = readList(key);
        if (list.isEmpty()) { toast("Empty"); return; }
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i)[0] + "\n" + list.get(i)[1];
        dialog().setTitle(title).setAdapter(cLightAdapter(names), (d, i) -> load(list.get(i)[1]))
            .setNeutralButton("Clear", (d, i) -> writeList(key, new ArrayList<>()))
            .setNegativeButton("Close", null).show();
    }

    // Destroy one tab's WebView safely: detach from its parent first,
    // stop any load, then destroy. Never throws into the UI.
    private void destroyTab(WebView w) {
        if (w == null) return;
        try {
            ViewGroup parent = (ViewGroup) w.getParent();
            if (parent != null) parent.removeView(w);
        } catch (Exception ignored) {}
        try { w.stopLoading(); } catch (Exception ignored) {}
        try { w.destroy(); } catch (Exception ignored) {}
    }

    // Close the tab at idx. Closing the current tab switches to the
    // neighbouring tab; closing the last remaining tab leaves one
    // fresh Home tab, so there is never a zero-tab state.
    private void closeTabAt(int idx) {
        if (idx < 0 || idx >= tabs.size()) return;
        WebView w = tabs.remove(idx);
        if (tabs.isEmpty()) {
            destroyTab(w);
            tabs.add(makeWebView());
            current = 0;
            showCurrent();
            load(HOME);
        } else {
            if (idx < current) current--;
            else if (idx == current)
                current = Math.min(idx, tabs.size() - 1);
            destroyTab(w);
            showCurrent();
        }
        saveTabs();
    }

    // Close every tab and leave one fresh Home tab.
    private void closeAllTabs() {
        hideFullscreenView();
        List<WebView> old = new ArrayList<>(tabs);
        tabs.clear();
        container.removeAllViews();
        for (WebView w : old) destroyTab(w);
        tabs.add(makeWebView());
        current = 0;
        showCurrent();
        load(HOME);
        saveTabs();
    }

    private void showTabs() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(6), dp(12), dp(6));

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        box.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            tabs.size() > 6 ? dp(360)
                : ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(8), 0, 0);
        box.addView(buttons);

        AlertDialog[] holder = new AlertDialog[1];

        Button newTabBtn = new Button(this);
        newTabBtn.setText("New tab");
        styleButton(newTabBtn, 0);
        newTabBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            newTab(HOME);
            saveTabs();
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        blp.rightMargin = dp(6);
        buttons.addView(newTabBtn, blp);

        Button closeAllBtn = new Button(this);
        closeAllBtn.setText("Close all tabs");
        styleButton(closeAllBtn, 1);
        closeAllBtn.setOnClickListener(v -> {
            if (tabs.size() <= 1) {
                closeAllTabs();
                if (holder[0] != null) holder[0].dismiss();
                toast("All tabs closed");
                return;
            }
            dialog().setTitle("Close all tabs?")
                .setMessage("Close all " + tabs.size()
                    + " tabs? One fresh Home tab will stay open.")
                .setPositiveButton("Close all", (d, i) -> {
                    closeAllTabs();
                    if (holder[0] != null) holder[0].dismiss();
                    toast("All tabs closed");
                })
                .setNegativeButton("Cancel", null).show();
        });
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
        blp2.rightMargin = dp(6);
        buttons.addView(closeAllBtn, blp2);

        Button cancelBtn = new Button(this);
        cancelBtn.setText("Cancel");
        styleButton(cancelBtn, 2);
        cancelBtn.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
        });
        buttons.addView(cancelBtn, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f));

        holder[0] = dialog().setTitle("Tabs (" + tabs.size() + ")")
            .setIcon(R.drawable.ic_menu_tabs)
            .setView(box).create();
        populateTabRows(list, holder);
        holder[0].show();
    }

    // (Re)build the tab rows in place, so closing a tab with its ✕
    // refreshes the list without closing the dialog.
    private void populateTabRows(LinearLayout list, AlertDialog[] holder) {
        list.removeAllViews();
        if (holder[0] != null)
            holder[0].setTitle("Tabs (" + tabs.size() + ")");
        for (int i = 0; i < tabs.size(); i++) {
            final int idx = i;
            String t = tabs.get(i).getTitle();
            String label = (i == current ? "● " : "○ ")
                + (TextUtils.isEmpty(t) ? "Home" : t);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(cLightBg(i, 18));
            row.setPadding(dp(14), dp(6), dp(6), dp(6));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(4); rlp.bottomMargin = dp(4);
            row.setLayoutParams(rlp);

            TextView title = new TextView(this);
            title.setText(label);
            title.setTextSize(16);
            title.setTextColor(0xFF3B174F);
            title.setTypeface(appFont(i == current));
            title.setSingleLine(true);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setPadding(0, dp(10), dp(8), dp(10));
            title.setOnClickListener(v -> {
                current = idx;
                showCurrent();
                saveTabs();
                if (holder[0] != null) holder[0].dismiss();
            });
            row.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button close = new Button(this);
            close.setText("✕");
            close.setTextSize(17);
            close.setContentDescription("Close tab " + label);
            styleButton(close, i + 1);
            close.setPadding(0, 0, 0, 0);
            close.setOnClickListener(v -> {
                closeTabAt(idx);
                populateTabRows(list, holder);
            });
            row.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));

            list.addView(row);
        }
    }

    private void findInPage() {
        EditText e = new EditText(this); e.setHint("Find in page");
        styleInput(e);
        dialog().setTitle("Find in page").setIcon(R.drawable.ic_menu_find).setView(e)
            .setPositiveButton("Find", (d, i) -> web().findAllAsync(e.getText().toString()))
            .setNeutralButton("Next", (d, i) -> web().findNext(true))
            .setNegativeButton("Close", (d, i) -> web().clearMatches()).show();
    }

    private boolean proxySupported() {
        return WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE);
    }

    private String dnsLabel() { return prefs.getString("dns_name", "System default"); }
    private String dnsUrl() { return prefs.getString("dns_url", "").trim(); }
    private boolean userProxyOn() {
        return prefs.getBoolean("proxy_enabled", false)
            && !prefs.getString("proxy_host", "").trim().isEmpty()
            && prefs.getInt("proxy_port", 0) >= 1;
    }

    /**
     * Applies network settings process-wide via AndroidX ProxyController.
     * Priority: user proxy (HTTP/HTTPS/SOCKS4/SOCKS5) wins; otherwise, if a
     * custom DNS (DoH) is chosen, a tiny localhost proxy resolves hostnames
     * through that DoH provider (WebView has no public DoH API). If both are
     * set, DNS is paused while the proxy is on and the user is told.
     */
    private void applyNetwork(boolean notify) {
        try { applyNetworkInner(notify); }
        catch (Throwable t) {
            // A proxy/DNS setting must NEVER crash the app.
            try { prefs.edit().putBoolean("proxy_enabled", false).apply(); } catch (Throwable ignored) {}
            if (notify) toast("⚠️ Proxy error — turned OFF, app safe");
        }
    }
    private void applyNetworkInner(boolean notify) {
        if (!proxySupported()) {
            if (notify) toast("Proxy/DNS not supported on this WebView");
            return;
        }
        java.util.concurrent.Executor ui = r -> runOnUiThread(r);
        if (userProxyOn()) {
            stopDnsProxy();
            String host = prefs.getString("proxy_host", "").trim();
            int port = prefs.getInt("proxy_port", 0);
            String type = prefs.getString("proxy_type", "http");
            String user = prefs.getString("proxy_user", "").trim();
            String pass = getProxyPassword();
            String rule;
            if (!user.isEmpty() && type.equals("http")) {
                // Auth in the rule crashes some WebViews: forward locally.
                try {
                    if (authProxy != null) authProxy.stop();
                    authProxy = new AuthProxy(host, port, user, pass);
                    rule = "http://127.0.0.1:" + authProxy.start();
                } catch (Exception e) {
                    prefs.edit().putBoolean("proxy_enabled", false).apply();
                    if (notify) toast("⚠️ Proxy failed to start — turned OFF");
                    return;
                }
            } else {
                rule = type + "://" + host + ":" + port;
            }
            ProxyConfig config;
            try {
                config = new ProxyConfig.Builder().addProxyRule(rule).build();
            } catch (Exception e) {
                // Some WebView versions reject auth in the proxy rule and
                // crash — never let a proxy setting brick the app.
                prefs.edit().putBoolean("proxy_enabled", false).apply();
                if (notify) toast("⚠️ Proxy not supported on this WebView — turned OFF");
                return;
            }
            ProxyController.getInstance().setProxyOverride(config, ui, () -> {
                if (notify) {
                    toast("Proxy ON: " + type.toUpperCase() + " " + host + ":" + port
                        + (dnsUrl().isEmpty() ? "" : " (DNS paused while proxy is on)"));
                    if (!tabs.isEmpty()) web().reload();
                }
            });
        } else if (!dnsUrl().isEmpty()) {
            new Thread(() -> {
                try {
                    int localPort = startDnsProxy(dnsUrl());
                    ProxyConfig config = new ProxyConfig.Builder()
                            .addProxyRule("http://127.0.0.1:" + localPort).build();
                    ProxyController.getInstance().setProxyOverride(config, ui, () -> {
                        if (notify) { toast("🌍 DNS: " + dnsLabel()); if (!tabs.isEmpty()) web().reload(); }
                    });
                } catch (Exception e) {
                    runOnUiThread(() -> { if (notify) toast("DNS failed to start, using system DNS"); });
                }
            }, "dex-dns-start").start();
        } else {
            stopDnsProxy();
            ProxyController.getInstance().clearProxyOverride(ui, () -> {
                if (notify) { toast("🌍 DNS: System default"); if (!tabs.isEmpty()) web().reload(); }
            });
        }
    }

    private synchronized int startDnsProxy(String url) throws Exception {
        if (dnsProxy != null && dnsProxyUrl.equals(url)) return dnsProxy.start();
        stopDnsProxy();
        dnsProxy = new DnsProxy(url);
        dnsProxyUrl = url;
        return dnsProxy.start();
    }
    private synchronized void stopDnsProxy() {
        if (dnsProxy != null) { dnsProxy.stop(); dnsProxy = null; dnsProxyUrl = ""; }
    }

    private void showDnsDialog() {
        String[] names = new String[DNS_PRESETS.length + 1];
        for (int i = 0; i < DNS_PRESETS.length; i++)
            names[i] = (DNS_PRESETS[i][0].equals(dnsLabel()) ? "● " : "○ ") + DNS_PRESETS[i][0];
        names[DNS_PRESETS.length] = "✏️ Custom DNS (personal DoH URL)…";
        dialog().setTitle("DNS — " + dnsLabel()).setIcon(R.drawable.ic_menu_dns)
            .setAdapter(cLightAdapter(names), (d, i) -> {
                if (i < DNS_PRESETS.length) {
                    prefs.edit().putString("dns_name", DNS_PRESETS[i][0])
                            .putString("dns_url", DNS_PRESETS[i][1]).apply();
                    if (userProxyOn() && !DNS_PRESETS[i][1].isEmpty())
                        toast("DNS saved — it starts when proxy is turned OFF");
                    applyNetwork(true);
                } else customDnsDialog();
            }).setNegativeButton("Close", null).show();
    }

    private void customDnsDialog() {
        EditText e = new EditText(this);
        styleInput(e);
        e.setHint("https://your-dns.example.com/dns-query");
        e.setSingleLine(true);
        String cur = dnsUrl();
        boolean isPreset = false;
        for (String[] pr : DNS_PRESETS) if (pr[1].equals(cur)) isPreset = true;
        if (!cur.isEmpty() && !isPreset) e.setText(cur);
        dialog().setTitle("✏️ Custom DNS (DoH)").setView(e)
            .setMessage("Paste any DNS-over-HTTPS URL, e.g. your personal AdGuard / NextDNS / Pi-hole DoH address.")
            .setPositiveButton("Apply", (d, i) -> {
                String url = e.getText().toString().trim();
                if (!url.startsWith("https://") || url.contains(" ")) {
                    toast("Enter a valid https:// DoH URL"); return;
                }
                prefs.edit().putString("dns_name", "Custom").putString("dns_url", url).apply();
                if (userProxyOn()) toast("DNS saved — it starts when proxy is turned OFF");
                applyNetwork(true);
            }).setNegativeButton("Cancel", null).show();
    }

    private void showProxyDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);

        CheckBox enable = new CheckBox(this);
        enable.setText("Use proxy");
        enable.setBackground(cLightBg(0, 16));
        enable.setTextColor(0xFF3B174F);
        enable.setTypeface(appFont(true));
        enable.setPadding(dp(16), dp(12), dp(16), dp(12));
        enable.setChecked(prefs.getBoolean("proxy_enabled", false));
        animateIcon(enable, 0, 1.03f);
        box.addView(enable);


        final String[] types = {"http", "https", "socks4", "socks5"};
        final String[] typeLabels = {"HTTP", "HTTPS", "SOCKS4", "SOCKS5"};
        Spinner typeIn = new Spinner(this);
        typeIn.setAdapter(cLightSpinnerAdapter(typeLabels));
        typeIn.setBackground(cLightBg(1, 14));
        int savedType = Arrays.asList(types).indexOf(prefs.getString("proxy_type", "http"));
        typeIn.setSelection(savedType >= 0 ? savedType : 0);
        box.addView(typeIn);

        EditText hostIn = new EditText(this);
        styleInput(hostIn);
        hostIn.setHint("Proxy host (e.g. 1.2.3.4 or proxy.example.com)");
        hostIn.setSingleLine(true);
        hostIn.setText(prefs.getString("proxy_host", ""));
        box.addView(hostIn);

        EditText portIn = new EditText(this);
        styleInput(portIn);
        portIn.setHint("Port (e.g. 8080)");
        portIn.setSingleLine(true);
        portIn.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        int savedPort = prefs.getInt("proxy_port", 0);
        boolean isAu = "3.26.75.16".equals(prefs.getString("proxy_host", ""));
        if (savedPort > 0 && !isAu) portIn.setText(String.valueOf(savedPort));
        if (isAu) portIn.setHint("Default");
        box.addView(portIn);

        EditText userIn = new EditText(this);
        styleInput(userIn);
        userIn.setHint("Username (optional)");
        userIn.setSingleLine(true);
        if (!isAu) userIn.setText(prefs.getString("proxy_user", "")); else userIn.setHint("Default");
        box.addView(userIn);

        EditText passIn = new EditText(this);
        styleInput(passIn);
        passIn.setHint("Password (optional)");
        passIn.setSingleLine(true);
        passIn.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (!isAu) passIn.setText(getProxyPassword()); else passIn.setHint("Default");
        box.addView(passIn);
        final boolean[] auPreset = {isAu};
        if (isAu) { portIn.setVisibility(View.GONE); userIn.setVisibility(View.GONE); passIn.setVisibility(View.GONE); }
        Button auBtn = new Button(this);
        auBtn.setText("🇦🇺 Australia server (DexBrowser)");
        styleButton(auBtn, 2);
        auBtn.setOnClickListener(v -> {
            enable.setChecked(true);
            hostIn.setText("3.26.75.16");
            // Port/user/password stay hidden — defaults set inside.
            portIn.setText(""); userIn.setText(""); passIn.setText("");
            portIn.setHint("Default"); userIn.setHint("Default"); passIn.setHint("Default");
            portIn.setVisibility(View.GONE); userIn.setVisibility(View.GONE); passIn.setVisibility(View.GONE);
            auPreset[0] = true;
            toast("🇦🇺 Australia server set — tap Apply");
        });
        box.addView(auBtn);

        TextView note = new TextView(this);
        note.setText("Note: while proxy is ON, custom DNS is paused (proxy resolves names). All proxy types supported: HTTP, HTTPS, SOCKS4, SOCKS5. Username/password is passed for HTTP/HTTPS proxies; some WebView versions may ignore proxy authentication.");
        note.setTextSize(12);
        note.setTextColor(themeFg());
        note.setTypeface(appFont(false));
        note.setPadding(0, dp(8), 0, dp(8));
        box.addView(note);

        dialog().setTitle("Proxy").setIcon(R.drawable.ic_menu_proxy).setView(box)
            .setPositiveButton("Apply", (d, i) -> {
                String host = hostIn.getText().toString().trim()
                        .replaceFirst("(?i)^https?://", "").replaceAll("/.*$", "");
                String portText = portIn.getText().toString().trim();
                if (auPreset[0]) {
                    prefs.edit().putBoolean("proxy_enabled", enable.isChecked())
                            .putString("proxy_type", "http")
                            .putString("proxy_host", "3.26.75.16").putInt("proxy_port", 18080)
                            .putString("proxy_user", "dexbrowser")
                            .remove("proxy_pass")
                            .putString("proxy_pass_enc", encryptProxyPassword("DexAU2026x9k")).apply();
                    applyNetwork(true);
                    return;
                }
                if (enable.isChecked()) {
                    int port;
                    try { port = Integer.parseInt(portText); }
                    catch (NumberFormatException e) { toast("Enter a valid port (1-65535)"); return; }
                    if (host.isEmpty() || host.contains(" ") || host.contains(":")
                            || !host.matches("[A-Za-z0-9._-]+")) {
                        toast("Enter a valid proxy host"); return;
                    }
                    if (port < 1 || port > 65535) { toast("Port must be 1-65535"); return; }
                    prefs.edit().putBoolean("proxy_enabled", true)
                            .putString("proxy_type", types[typeIn.getSelectedItemPosition()])
                            .putString("proxy_host", host).putInt("proxy_port", port)
                            .putString("proxy_user", userIn.getText().toString().trim())
                            .remove("proxy_pass")
                            .putString("proxy_pass_enc", encryptProxyPassword(passIn.getText().toString())).apply();
                } else {
                    int port = 0;
                    try { port = Integer.parseInt(portText); } catch (Exception ignored) {}
                    prefs.edit().putBoolean("proxy_enabled", false)
                            .putString("proxy_type", types[typeIn.getSelectedItemPosition()])
                            .putString("proxy_host", host).putInt("proxy_port", port)
                            .putString("proxy_user", userIn.getText().toString().trim())
                            .remove("proxy_pass")
                            .putString("proxy_pass_enc", encryptProxyPassword(passIn.getText().toString())).apply();
                }
                applyNetwork(true);
            })
            .setNegativeButton("Cancel", null).show();
    }

    // Menu rows with Flaticon icons (res/drawable/ic_menu_*.png, credit in
    // About + README) instead of emoji.
    private ArrayAdapter<String> iconAdapter(String[] items, int[] icons) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            @Override public View getView(int pos, View convert, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, convert, parent);
                styleRow(t, pos);
                t.setCompoundDrawablesWithIntrinsicBounds(icons[pos], 0, 0, 0);
                t.setCompoundDrawablePadding(dp(14));
                t.setTextSize(16);
                return t;
            }
        };
    }

    private int searchEngineIndex() {
        String name = prefs.getString("search_engine", "Google");
        for (int i = 0; i < SEARCH_ENGINES.length; i++)
            if (SEARCH_ENGINES[i][0].equals(name)) return i;
        return 0;  // Google default / unknown value fallback
    }
    private String searchEngineName() { return SEARCH_ENGINES[searchEngineIndex()][0]; }
    private String searchEngineTemplate() { return SEARCH_ENGINES[searchEngineIndex()][1]; }

    // Official favicon for a domain via Google's s2 service, cached in
    // memory; fetched off-thread once, then the picker row redraws.
    private void loadFavicon(String domain, ArrayAdapter<?> adapter) {
        if (faviconCache.containsKey(domain) || faviconFetching.contains(domain)) return;
        faviconFetching.add(domain);
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(
                    "https://www.google.com/s2/favicons?domain=" + domain + "&sz=64")
                    .openConnection();
                c.setConnectTimeout(6000); c.setReadTimeout(6000);
                try (InputStream in = c.getInputStream()) {
                    bmp = BitmapFactory.decodeStream(in);
                }
            } catch (Exception ignored) {}
            final Bitmap got = bmp;
            runOnUiThread(() -> {
                faviconFetching.remove(domain);
                if (got != null) {
                    faviconCache.put(domain, got);
                    adapter.notifyDataSetChanged();
                }
            });
        }).start();
    }

    private void showSearchEngineDialog() {
        String[] names = new String[SEARCH_ENGINES.length];
        int cur = searchEngineIndex();
        for (int i = 0; i < SEARCH_ENGINES.length; i++)
            names[i] = (i == cur ? "\u25cf " : "\u25cb ") + SEARCH_ENGINES[i][0]
                + (i == 0 ? " (default)" : "");
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_list_item_1, names) {
            @Override public View getView(int pos, View convert, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, convert, parent);
                String domain = SEARCH_ENGINES[pos][2];
                Bitmap bmp = faviconCache.get(domain);
                if (bmp != null) {
                    BitmapDrawable icon = new BitmapDrawable(getResources(), bmp);
                    int s = dp(28);
                    icon.setBounds(0, 0, s, s);
                    tv.setCompoundDrawables(icon, null, null, null);
                } else {
                    tv.setCompoundDrawables(null, null, null, null);
                    loadFavicon(domain, this);
                }
                styleRow(tv, pos);
                tv.setCompoundDrawablePadding(dp(14));
                tv.setTextSize(16);
                return tv;
            }
        };
        dialog().setTitle("Search engine \u2014 " + searchEngineName())
            .setIcon(R.drawable.ic_menu_find)
            .setAdapter(adapter, (d, i) -> {
                prefs.edit().putString("search_engine", SEARCH_ENGINES[i][0]).apply();
                toast("Search engine: " + SEARCH_ENGINES[i][0]);
            }).setNegativeButton("Close", null).show();
    }

    private void showFontDialog() {
        String[] names = new String[FONTS.length];
        int cur = fontIndex();
        for (int i = 0; i < FONTS.length; i++)
            names[i] = (i == cur ? "\u25cf " : "\u25cb ") + FONTS[i][0]
                + (i == 0 ? " (original)" : "");
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(
                this, android.R.layout.simple_list_item_1, names) {
            @Override public View getView(int pos, View convert, ViewGroup parent) {
                TextView tv = (TextView) super.getView(pos, convert, parent);
                styleRow(tv, pos);
                tv.setTextSize(16);
                // Preview each row in its own font; Default row = original.
                String family = FONTS[pos][1];
                tv.setTypeface(family.isEmpty()
                    ? Typeface.defaultFromStyle(Typeface.NORMAL)
                    : Typeface.create(family, Typeface.NORMAL));
                return tv;
            }
        };
        dialog().setTitle("Font \u2014 " + fontName())
            .setIcon(R.drawable.ic_menu_settings)
            .setAdapter(adapter, (d, i) -> {
                if (i == fontIndex()) return;
                prefs.edit().putString("font_choice", FONTS[i][0]).apply();
                toast("Font: " + FONTS[i][0]);
                saveTabs(); recreate();  // rebuild UI + homepage in new font
            }).setNegativeButton("Close", null).show();
    }

    // Passkey fallback: if a site's passkey is blocked inside WebView
    // (Android restricts FOR_BROWSER to privileged browsers), open the
    // current page in a Chrome Custom Tab where passkeys work. Note:
    // Custom Tab uses Chrome's cookies/session, not the DexBrowser
    // profile, so login there does not sign in inside DexBrowser.
    private void openPasskeyCustomTab() {
        String u = tabs.isEmpty() ? null : web().getUrl();
        if (u == null || !(u.startsWith("http://") || u.startsWith("https://"))) {
            toast("Open a website first, then use Passkey login");
            return;
        }
        try {
            // Custom Tabs protocol without the browser library:
            // session extra marks it as a Custom Tab for Chrome.
            Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
            it.putExtra("android.support.customtabs.extra.TITLE_VISIBILITY", 1);
            startActivity(it);
        } catch (Exception e) {
            try {
                Intent it = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                startActivity(Intent.createChooser(it, "Open for passkey login"));
            } catch (Exception ignored) {
                toast("No browser found for passkey login");
            }
        }
    }

    private void showMenu() {
        String[] items = {"About", "💖 Donate",
            "Check for updates (" + APP_VERSION + ")",
            "Extensions / Wallets: " + walletLabel(),
            "Add bookmark", "Bookmarks", "History", "Downloads", "Find in page",
            (night ? "Day mode" : "Night mode"),
            (desktop ? "Mobile mode" : "Desktop mode"),
            (adblock ? "Ad-block: ON" : "Ad-block: OFF"),
            "Profiles: " + activeProfileLabel(),
            (prefs.getBoolean("proxy_enabled", false)
                ? "Proxy: ON (" + prefs.getString("proxy_type", "http").toUpperCase() + " "
                  + prefs.getString("proxy_host", "") + ":" + prefs.getInt("proxy_port", 0) + ")"
                : "Proxy: OFF"),
            "DNS: " + dnsLabel(),
            (blockAdult ? "Block adult content: ON" : "Block adult content: OFF"),
            (antiTrack ? "Anti-tracking: ON" : "Anti-tracking: OFF"),
            (locationOn ? "Location: ON" : "Location: OFF"),
            "Homepage: " + homepageLabel(),
            "Search engine: " + searchEngineName(),
            (newsFeed ? "News feed: ON" : "News feed: OFF"),
            "Font: " + fontName(),
            "Export settings", "Import settings",
            "Share page", "Copy URL", "Send feedback", "Clear data…", "🔒 Privacy Policy",
            "🔑 Passkey login (Custom Tab)"};
        int[] icons = {R.drawable.ic_menu_about, R.drawable.ic_menu_feedback,
            R.drawable.ic_menu_update, R.drawable.ic_menu_privacy,
            R.drawable.ic_menu_bookmark_add, R.drawable.ic_menu_bookmarks,
            R.drawable.ic_menu_history, R.drawable.ic_menu_import,
            R.drawable.ic_menu_find,
            night ? R.drawable.ic_menu_day : R.drawable.ic_menu_night,
            desktop ? R.drawable.ic_menu_mobile : R.drawable.ic_menu_desktop,
            R.drawable.ic_menu_adblock, R.drawable.ic_menu_profiles,
            R.drawable.ic_menu_proxy, R.drawable.ic_menu_dns,
            R.drawable.ic_menu_adult, R.drawable.ic_menu_antitrack,
            R.drawable.ic_menu_location, R.drawable.ic_menu_homepage,
            R.drawable.ic_menu_find, R.drawable.ic_menu_menu,
            R.drawable.ic_menu_settings,
            R.drawable.ic_menu_export, R.drawable.ic_menu_import,
            R.drawable.ic_menu_share, R.drawable.ic_menu_share,
            R.drawable.ic_menu_feedback, R.drawable.ic_menu_clear,
            R.drawable.ic_menu_privacy, R.drawable.ic_menu_privacy};
        dialog().setTitle("DexBrowser")
            .setIcon(R.drawable.ic_menu_settings)
            .setAdapter(iconAdapter(items, icons), (d, i) -> {
            switch (i) {
                case 0: showAbout(); break;
                case 1: showDonate(); break;
                case 2: checkForUpdates(true); break;
                case 3: showWalletPicker(); break;
                case 4: {
                    String u = web().getUrl();
                    if (u != null && !u.startsWith("dex://")) {
                        List<String[]> b = readList("bookmarks");
                        b.add(0, new String[]{TextUtils.isEmpty(web().getTitle()) ? u : web().getTitle(), u});
                        writeList("bookmarks", b); toast("Bookmarked");
                    } break; }
                case 5: showList("bookmarks", "Bookmarks"); break;
                case 6: showList("history", "History"); break;
                case 7: showDownloads(); break;
                case 8: findInPage(); break;
                case 9: night = !night; prefs.edit().putBoolean("night", night).apply(); saveTabs(); recreate(); break;
                case 10: desktop = !desktop; prefs.edit().putBoolean("desktop", desktop).apply();
                        for (WebView w : tabs) { applyUa(w.getSettings()); w.reload(); } break;
                case 11: adblock = !adblock; prefs.edit().putBoolean("adblock", adblock).apply();
                        toast("Ad-block " + (adblock ? "ON" : "OFF")); web().reload(); break;
                case 12: showProfiles(); break;
                case 13: showProxyDialog(); break;
                case 14: showDnsDialog(); break;
                case 15: blockAdult = !blockAdult; prefs.edit().putBoolean("block_adult", blockAdult).apply();
                        toast("🔞 Adult filter " + (blockAdult ? "ON — tip: AdGuard Family DNS blocks even more" : "OFF"));
                        web().reload(); break;
                case 16: antiTrack = !antiTrack; prefs.edit().putBoolean("anti_track", antiTrack).apply();
                        for (WebView w : tabs) activeCookieManager().setAcceptThirdPartyCookies(w, !antiTrack);
                        toast("🕵️ Anti-tracking " + (antiTrack ? "ON" : "OFF")); web().reload(); break;
                case 17: locationOn = !locationOn; prefs.edit().putBoolean("location_on", locationOn).apply();
                        toast("📍 Location " + (locationOn ? "ON (sites will ask)" : "OFF (all sites denied)")); break;
                case 18: showHomepageDialog(); break;
                case 19: showSearchEngineDialog(); break;
                case 20: newsFeed = !newsFeed;
                        prefs.edit().putBoolean("news_feed", newsFeed).apply();
                        toast("📰 News feed " + (newsFeed ? "ON" : "OFF"));
                        { String u = web().getUrl();
                          if (u != null && u.startsWith("dex://home")) web().reload(); }
                        break;
                case 21: showFontDialog(); break;
                case 22: exportSettings(); break;
                case 23: importSettings(); break;
                case 24: sharePage(); break;
                case 25: copyUrl(); break;
                case 26: showFeedback(); break;
                case 27: showClearData(); break;
                case 28: newTab("https://dexterbots.eu.cc/dex-browser/privacy.html"); break;
                case 29: openPasskeyCustomTab(); break;
            }
        }).show();
    }






    // ---------- External / app links ----------
    // https app links must be sent to their app package explicitly:
    // a plain ACTION_VIEW lets the default browser (Chrome) claim
    // e.g. bkcode.vip / t.me and land on a download page instead.
    private boolean tryView(Uri uri, String pkg) {
        try {
            Intent it = new Intent(Intent.ACTION_VIEW, uri);
            if (pkg != null) it.setPackage(pkg);
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(it);
            return true;
        } catch (Exception e) { return false; }
    }

    private boolean openAppLink(Uri uri) {
        String host = uri.getHost();
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        String[][] apps = {
            {"t.me", "org.telegram.messenger"},
            {"telegram.me", "org.telegram.messenger"},
            {"telegram.dog", "org.telegram.messenger"},
            {"wa.me", "com.whatsapp"},
            {"api.whatsapp.com", "com.whatsapp"},
            {"chat.whatsapp.com", "com.whatsapp"},
            {"x.com", "com.twitter.android"},
            {"twitter.com", "com.twitter.android"},
            {"www.youtube.com", "com.google.android.youtube"},
            {"youtube.com", "com.google.android.youtube"},
            {"youtu.be", "com.google.android.youtube"},
            {"www.instagram.com", "com.instagram.android"},
            {"instagram.com", "com.instagram.android"},
            {"www.facebook.com", "com.facebook.katana"},
            {"facebook.com", "com.facebook.katana"},
            {"bkcode.vip", "com.bitkeep.wallet"},
            {"metamask.app.link", "io.metamask"},
            {"phantom.app", "app.phantom"},
            {"app.tonkeeper.com", "com.ton_keeper"},
        };
        for (String[] a : apps)
            if (host.equals(a[0])) return tryView(uri, a[1]);
        return false;
    }

    private void openExternalScheme(String u, String scheme) {
        try {
            if (scheme.equals("intent")) {
                Intent it = Intent.parseUri(u, Intent.URI_INTENT_SCHEME);
                it.addCategory(Intent.CATEGORY_BROWSABLE);
                it.setComponent(null);
                it.setSelector(null);
                try { startActivity(it); return; }
                catch (Exception e) {
                    String fb = it.getStringExtra("browser_fallback_url");
                    if (fb != null && (fb.startsWith("https://") || fb.startsWith("http://")))
                        web().loadUrl(fb);
                    return;
                }
            }
            if (scheme.equals("tg")) {
                if (tryView(Uri.parse(u), "org.telegram.messenger")) return;
            }
            if (scheme.equals("market")) {
                if (tryView(Uri.parse(u), "com.android.vending")) return;
            }
            // tel, mailto, sms, geo, whatsapp, okx, metamask, tonkeeper,
            // phantom, binance and any other app scheme: hand to Android.
            tryView(Uri.parse(u), null);
        } catch (Exception ignored) {}
    }

    // ---------- Wallet bridge (Extensions / Wallets) ----------
    // One global bridge for all profiles. The chosen default wallet and
    // the last dApp URL persist in the shared "dex" prefs, so they are
    // remembered across profiles, tabs and restarts.
    private int walletIndex() {
        String id = prefs.getString("wallet_default", "");
        for (int i = 0; i < WALLETS.length; i++)
            if (WALLETS[i][0].equals(id)) return i;
        return -1;
    }
    private String walletLabel() {
        int i = walletIndex();
        return i >= 0 ? WALLETS[i][1] : "Choose";
    }

    private void showWalletPicker() {
        String[] rows = new String[WALLETS.length];
        int cur = walletIndex();
        for (int i = 0; i < WALLETS.length; i++)
            rows[i] = (i == cur ? "\u25cf " : "\u25cb ") + WALLETS[i][1]
                + "\n" + WALLETS[i][2];
        String u = tabs.isEmpty() ? null : web().getUrl();
        boolean onSite = u != null && u.startsWith("http");
        // Custom view: setMessage()+setAdapter() hides the wallet list on
        // some Android versions, so message + list go in one layout.
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(10), dp(18), dp(4));
        TextView msg = new TextView(this);
        msg.setText("One main wallet bridge for every profile. "
            + (onSite
                ? "Tap a wallet to open this page inside it -- connect, "
                  + "sign and pay there, no popup problems."
                : "Tap a wallet to make it your default. On a dApp page, "
                  + "tap again to open the page inside the wallet."));
        msg.setTextSize(14);
        msg.setTextColor(themeFg());
        box.addView(msg);
        ListView list = new ListView(this);
        list.setDividerHeight(dp(6));
        list.setAdapter(cLightAdapter(rows));
        box.addView(list, new LinearLayout.LayoutParams(-1, dp(380)));
        AlertDialog dlg = dialog().setTitle("Extensions / Wallets")
            .setIcon(R.drawable.ic_menu_privacy)
            .setView(box)
            .setNegativeButton("Close", null).create();
        list.setOnItemClickListener((parent, view, i, id) -> {
            prefs.edit().putString("wallet_default", WALLETS[i][0]).apply();
            dlg.dismiss();
            if (onSite) openInWallet(i, u);
            else toast("Default wallet: " + WALLETS[i][1]);
        });
        dlg.show();
    }

    private String urlEnc(String u) {
        try { return URLEncoder.encode(u, "UTF-8"); }
        catch (Exception e) { return u; }
    }

    // Official deep link that opens the dApp inside the wallet app, or
    // null when the wallet offers none (Binance: externally supplied
    // deep links can no longer open its dApp browser).
    private String walletDeepLink(int i, String url) {
        String enc = urlEnc(url);
        switch (WALLETS[i][0]) {
            case "metamask":
                return "https://metamask.app.link/dapp/"
                    + url.replaceFirst("^https?://", "");
            case "phantom": {
                String ref = url;
                try { Uri uri = Uri.parse(url);
                      ref = uri.getScheme() + "://" + uri.getHost(); }
                catch (Exception ignored) {}
                return "https://phantom.app/ul/browse/" + enc
                    + "?ref=" + urlEnc(ref);
            }
            case "okx":
                return "okx://wallet/dapp/url?dappUrl=" + enc;
            case "bitget":
                // Android: https://bkcode.vip form (Bitget Wallet docs).
                return "https://bkcode.vip?action=DApp&actionID="
                    + java.util.UUID.randomUUID()
                    + "&dappName=DexBrowser&url=" + enc;
            case "keeper":
                return "https://app.tonkeeper.com/dapp/" + enc;
            default:
                return null; // binance
        }
    }

    private void openInWallet(int i, String url) {
        prefs.edit().putString("wallet_default", WALLETS[i][0])
            .putString("wallet_last_dapp", url).apply();
        String name = WALLETS[i][1];
        String deep = walletDeepLink(i, url);
        if (deep != null) {
            // Pin the intent to the wallet package: https deep links
            // (bkcode.vip, metamask.app.link...) otherwise get claimed
            // by Chrome and end on the wallet download page.
            if (tryView(Uri.parse(deep), WALLETS[i][3])) {
                toast("Opening in " + name + " \u2026");
                return;
            }
            // Deep link refused but app installed: open the app itself
            // with the dApp link copied, never the download page.
            Intent launch = getPackageManager()
                .getLaunchIntentForPackage(WALLETS[i][3]);
            if (launch != null) {
                try {
                    ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                        .setPrimaryClip(ClipData.newPlainText("dapp", url));
                } catch (Exception ignored) {}
                startActivity(launch);
                toast("dApp link copied -- paste it in " + name);
                return;
            }
            // OKX scheme failed (app missing): official download wrapper.
            if (WALLETS[i][0].equals("okx")) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://web3.okx.com/download?deeplink=" + urlEnc(deep))));
                    return;
                } catch (Exception ignored) {}
            }
        } else {
            // Binance: copy the dApp URL, open the app; user pastes it
            // into Wallet > Discover search. Honest, works every time.
            try {
                ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("dapp", url));
            } catch (Exception ignored) {}
            Intent launch = getPackageManager()
                .getLaunchIntentForPackage(WALLETS[i][3]);
            if (launch != null) {
                startActivity(launch);
                toast("dApp link copied -- paste it in Binance Wallet > Discover");
                return;
            }
        }
        // Wallet app not installed / link failed: official download page,
        // and copy the dApp URL so nothing is lost.
        try {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                .setPrimaryClip(ClipData.newPlainText("dapp", url));
        } catch (Exception ignored) {}
        toast(name + " not found -- dApp link copied, opening download page");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse(WALLETS[i][4])));
        } catch (Exception ignored) {}
    }

    // Native side of the injected provider shim. Connect/sign requests
    // from the page land here (queued in JS, one at a time): open the
    // remembered default wallet with the page, or show the picker when
    // no default is chosen yet. No signature is ever faked -- the JS
    // side rejects with a clear message after handing off.
    private class WalletBridge {
        // The WebView this bridge belongs to, so the request origin is
        // read from the native side -- a URL supplied by page JavaScript
        // is never trusted (a page could claim to be any dApp).
        private final WebView owner;
        WalletBridge(WebView owner) { this.owner = owner; }

        @JavascriptInterface
        public void request(String method, String ignoredUrl) {
            final String m = (method == null) ? ""
                : method.replaceAll("[^A-Za-z0-9_]", "");
            runOnUiThread(() -> {
                long now = System.currentTimeMillis();
                if (walletPromptShowing || now - lastWalletPromptAt < 5000) return;
                String current = owner.getUrl();
                Uri uri = current == null ? null : Uri.parse(current);
                // HTTPS only: a plain-http page may not ask for a wallet.
                if (uri == null || !"https".equals(uri.getScheme())
                        || uri.getHost() == null) {
                    toast("\u26a0\ufe0f Wallet requests are only allowed on https sites");
                    return;
                }
                String origin = "https://" + uri.getHost()
                    + (uri.getPort() > 0 ? ":" + uri.getPort() : "");
                int i = walletIndex();
                String walletName = i >= 0 ? WALLETS[i][1] : "your wallet (choose next)";
                walletPromptShowing = true;
                lastWalletPromptAt = now;
                // Native approval first: nothing opens, connects or signs
                // until the user taps Allow here -- and even then the
                // connect/sign itself happens inside the wallet app,
                // behind the wallet's own password and confirmation tap.
                // DexBrowser never sees keys and never fakes a signature.
                dialog().setTitle("\ud83d\udd10 Wallet request")
                    .setMessage(origin + " is asking to open " + walletName + ".\n\n"
                        + "Request: " + (m.isEmpty() ? "connect" : m) + "\n"
                        + "Site: " + origin + "\n\n"
                        + "Allow opens the wallet app with this site. "
                        + "Connecting/signing still needs your wallet "
                        + "password and tap inside the wallet -- nothing "
                        + "happens automatically.")
                    .setPositiveButton("Allow", (d, w) -> {
                        walletPromptShowing = false;
                        if (i >= 0) openInWallet(i, current);
                        else showWalletPicker();
                    })
                    .setNegativeButton("Cancel", (d, w) -> walletPromptShowing = false)
                    .setOnCancelListener(d -> walletPromptShowing = false)
                    .show();
            });
        }
    }

    // ---------- Proxy password: encrypted at rest (Android Keystore) ----------
    // Stored as Base64(IV || AES-GCM ciphertext) under "proxy_pass_enc";
    // the key never leaves the Keystore. Legacy plaintext "proxy_pass"
    // is migrated on first run and removed. The password is excluded
    // from settings-backup export (and ignored on import).
    private SecretKey proxyPassKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias("dexbrowser_proxy_pass"))
            return ((KeyStore.SecretKeyEntry) ks.getEntry(
                "dexbrowser_proxy_pass", null)).getSecretKey();
        KeyGenerator kg = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder("dexbrowser_proxy_pass",
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build());
        return kg.generateKey();
    }

    private String encryptProxyPassword(String plain) {
        if (plain == null || plain.isEmpty()) return "";
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, proxyPassKey());
            byte[] iv = c.getIV();
            byte[] ct = c.doFinal(plain.getBytes("UTF-8"));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Exception e) {
            return ""; // never fall back to storing plaintext
        }
    }

    private String getProxyPassword() {
        String enc = prefs.getString("proxy_pass_enc", "");
        if (!enc.isEmpty()) {
            try {
                byte[] raw = Base64.decode(enc, Base64.NO_WRAP);
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.DECRYPT_MODE, proxyPassKey(),
                    new GCMParameterSpec(128, raw, 0, 12));
                return new String(c.doFinal(raw, 12, raw.length - 12), "UTF-8");
            } catch (Exception e) {
                return "";
            }
        }
        return prefs.getString("proxy_pass", "");
    }

    private void migrateProxyPassword() {
        String legacy = prefs.getString("proxy_pass", "");
        if (!legacy.isEmpty() && prefs.getString("proxy_pass_enc", "").isEmpty()) {
            String enc = encryptProxyPassword(legacy);
            if (!enc.isEmpty())
                prefs.edit().putString("proxy_pass_enc", enc)
                    .remove("proxy_pass").apply();
        } else if (!legacy.isEmpty()) {
            prefs.edit().remove("proxy_pass").apply();
        }
    }

    // ---------- About (creator details live here, not in main menu) ----------
    private void showAbout() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, dp(4));
        TextView info = new TextView(this);
        info.setText("🌐 DexBrowser " + APP_VERSION + "\n"
            + "Fast & light Android browser\n\n"
            + "👑 Creator: Dexter\n\n"
            + "✨ Unlimited Gmail profiles · Ad-block · Anti-tracking\n"
            + "🌍 Custom DNS · 🌐 All proxy types · 🌙 Night mode\n"
            + "💾 Settings backup · 🔑 Password saving per profile\n\n"
            + "Tap a link below:");
        info.setTextSize(15);
        info.setTextColor(themeFg());
        info.setTypeface(appFont(false));
        box.addView(info);
        box.addView(aboutLink("✈️ Telegram: @DexterBotsHub", "https://t.me/DexterBotsHub", 0));
        box.addView(aboutLink("🐙 GitHub: @XDOTDEX", "https://github.com/XDOTDEX", 1));
        box.addView(aboutLink("🌍 Website: dexterbots.eu.cc/dex-browser",
                "https://dexterbots.eu.cc/dex-browser/", 2));
        TextView donateLink = aboutLink("💖 Donate — support DexBrowser", "", 3);
        donateLink.setOnClickListener(v -> showDonate());
        box.addView(donateLink);
        box.addView(aboutLink("🔒 Privacy Policy",
                "https://dexterbots.eu.cc/dex-browser/privacy.html", 5));
        box.addView(aboutLink("Icons designed by Flaticon (Freepik) — flaticon.com",
                "https://www.flaticon.com/", 4));
        dialog().setTitle("About DexBrowser").setIcon(R.drawable.ic_menu_about)
            .setView(box)
            .setPositiveButton("🔄 Check for updates", (d, i) -> checkForUpdates(true))
            .setNeutralButton("💬 Send feedback", (d, i) -> showFeedback())
            .setNegativeButton("Close", null).show();
    }

    private TextView aboutLink(String label, String url, int pos) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(16);
        t.setBackground(cLightBg(pos, 18));
        t.setTextColor(0xFF3B174F);
        t.setTypeface(appFont(true));
        t.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> newTab(url));
        return t;
    }

    // ---------- Donate ----------
    private void showDonate() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, dp(4));
        TextView intro = new TextView(this);
        intro.setText("💖 DexBrowser is free and open source.\n"
            + "If it helps you, a small donation keeps it growing. Thank you!\n\n"
            + "Use the Copy button under an option:");
        intro.setTextSize(15);
        intro.setTextColor(themeFg());
        intro.setTypeface(appFont(false));
        box.addView(intro);
        box.addView(donateRow("🟨 Binance UID",
            DONATE_BINANCE_UID, 0));
        box.addView(donateRow("🟡 EVM", DONATE_EVM, 1));
        box.addView(donateRow("🟣 Solana", DONATE_SOLANA, 2));
        TextView tg = aboutLink("✈️ Telegram: @DexterBotsHub", "https://t.me/DexterBotsHub", 3);
        box.addView(tg);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        dialog().setTitle("💖 Donate").setIcon(R.drawable.ic_menu_feedback)
            .setView(scroll)
            .setNegativeButton("Close", null).show();
    }

    private View donateRow(String label, String address, int pos) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(cLightBg(pos, 18));
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10);
        row.setLayoutParams(rowLp);
        TextView t = new TextView(this);
        t.setText(label + "\n" + address);
        t.setTextSize(14);
        t.setTextColor(0xFF3B174F);
        t.setTypeface(appFont(false));
        t.setTextIsSelectable(true);
        row.addView(t);
        Button copy = new Button(this);
        copy.setText("⧉ Copy");
        copy.setAllCaps(false);
        copy.setTextSize(15);
        styleButton(copy, pos + 1);
        copy.setBackground(cLightBg(pos + 1, 999));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(40));
        lp.topMargin = dp(8);
        copy.setLayoutParams(lp);
        copy.setPadding(dp(22), 0, dp(22), 0);
        View.OnClickListener copyAction = v -> {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                .setPrimaryClip(ClipData.newPlainText(label, address));
            toast("💖 " + label + " copied");
        };
        copy.setOnClickListener(copyAction);
        t.setOnClickListener(copyAction);
        row.addView(copy);
        return row;
    }

    // ---------- In-app update check ----------
    // Checks GitHub Releases (max once/day automatically, anytime manually
    // from the menu). Never installs silently: if a newer version exists,
    // the user taps Download, the APK downloads in-app via DownloadManager
    // (no website), and the system installer opens for their confirmation.
    // Android 13+ needs POST_NOTIFICATIONS granted at runtime; without it
    // the system shows notifications as blocked and the toggle cannot be
    // turned on. Asked on start and on a manual update check.
    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATIONS);
        }
    }

    private void notifyUpdateAvailable(String tag) {
        if (tag.equals(prefs.getString("notified_update_tag", ""))) return;
        prefs.edit().putString("notified_update_tag", tag).apply();
        try {
            NotificationManager nm = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                    "dex_updates", "DexBrowser updates",
                    NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription("New DexBrowser versions");
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent(this, MainActivity.class);
            open.putExtra("open_update", true);
            open.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 23
                    ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getActivity(this, 2006, open, piFlags);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, "dex_updates")
                : new Notification.Builder(this);
            b.setSmallIcon(R.drawable.ic_menu_update)
                .setContentTitle("DexBrowser " + tag + " available")
                .setContentText("Tap to download the update inside DexBrowser")
                .setContentIntent(pi)
                .setAutoCancel(true);
            nm.notify(2006, b.build());
        } catch (Exception ignored) {}
    }

    private void checkForUpdates(boolean manual) {
        if (manual) requestNotificationPermission();
        long now = System.currentTimeMillis();
        if (!manual) {
            // Auto: at most one successful check per 6h; a failed attempt
            // only pauses auto retries for 30min (it used to stamp the
            // 24h gate before the request, so one failure hid updates
            // for a whole day).
            if (now - prefs.getLong("last_update_check", 0)
                    < 6L * 60 * 60 * 1000) return;
            if (now - prefs.getLong("last_update_attempt", 0)
                    < 30L * 60 * 1000) return;
            prefs.edit().putLong("last_update_attempt", now).apply();
        }
        if (manual) toast("\uD83D\uDD04 Checking for updates\u2026");
        new Thread(() -> {
            String latest = null;
            String releaseBody = "";
            String releaseName = "";
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(UPDATE_API).openConnection();
                c.setConnectTimeout(12000);
                c.setReadTimeout(12000);
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", "DexBrowser/" + APP_VERSION);
                if (c.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader r = new BufferedReader(
                            new InputStreamReader(c.getInputStream(), "UTF-8"))) {
                        String line;
                        while ((line = r.readLine()) != null) sb.append(line);
                    }
                    JSONObject rel = new JSONObject(sb.toString());
                    latest = rel.optString("tag_name", "").trim();
                    releaseName = rel.optString("name", "").trim();
                    releaseBody = rel.optString("body", "").trim();
                }
                c.disconnect();
            } catch (Exception ignored) {}
            if (latest == null || latest.isEmpty()) {
                // API failed/rate-limited: read the tag from the redirect
                // of the public releases page (no API quota involved).
                try {
                    HttpURLConnection c = (HttpURLConnection)
                        new URL(UPDATE_LATEST_PAGE).openConnection();
                    c.setInstanceFollowRedirects(false);
                    c.setConnectTimeout(12000);
                    c.setReadTimeout(12000);
                    c.setRequestProperty("User-Agent",
                        "DexBrowser/" + APP_VERSION);
                    int code = c.getResponseCode();
                    String loc = c.getHeaderField("Location");
                    c.disconnect();
                    if ((code == 301 || code == 302) && loc != null) {
                        int i = loc.indexOf("/releases/tag/");
                        if (i >= 0) latest = loc.substring(
                            i + "/releases/tag/".length()).trim();
                    }
                } catch (Exception ignored) {}
            }
            final String tag = latest;
            final String notes = cleanChangelog(releaseBody);
            final String relName = releaseName;
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (tag == null || tag.isEmpty()) {
                    if (manual) toast("\uD83D\uDD04 Could not check for updates -- try again in a bit");
                } else {
                    prefs.edit().putLong("last_update_check",
                        System.currentTimeMillis()).apply();
                    if (isNewerVersion(tag, APP_VERSION)) {
                        notifyUpdateAvailable(tag);
                        if (!manual) return;
                        TextView msg = new TextView(this);
                        msg.setText("DexBrowser " + tag + " is available.\n"
                            + "You are on " + APP_VERSION + ".\n\n"
                            + "\u2728 What's new / Fixed"
                            + (relName.isEmpty() ? "" : " \u2014 " + relName) + "\n\n"
                            + (notes.isEmpty()
                                ? "Bug fixes and improvements."
                                : notes)
                            + "\n\nTap Download \u2014 the APK downloads inside "
                            + "DexBrowser (no website), then the installer "
                            + "opens. Your profiles, logins and settings "
                            + "stay as they are.");
                        msg.setTextSize(15);
                        msg.setTextColor(themeFg());
                        msg.setTypeface(appFont(false));
                        int pad = dp(20);
                        msg.setPadding(pad, dp(8), pad, dp(4));
                        ScrollView scroll = new ScrollView(this);
                        scroll.addView(msg);
                        dialog()
                            .setTitle("\uD83D\uDD04 Update available")
                            .setView(scroll)
                            .setPositiveButton("\u2B07\uFE0F Download", (d, i) -> downloadUpdate(tag))
                            .setNegativeButton("Later", null)
                            .show();
                    } else if (manual) {
                        toast("\u2705 DexBrowser is up to date (" + APP_VERSION + ")");
                    }
                }
            });
        }).start();
    }


    // ---------- In-app update download + installer ----------
    private File updateFile(String fileName) {
        File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        return dir == null ? null : new File(dir, fileName);
    }

    private void registerUpdateReceiver() {
        if (updateReceiverRegistered) return;
        updateReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                long id = intent.getLongExtra(
                    DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (id != -1 && id == prefs.getLong("update_download_id", -1))
                    handleUpdateDownloadComplete(id);
            }
        };
        IntentFilter filter =
            new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        if (Build.VERSION.SDK_INT >= 33)
            registerReceiver(updateReceiver, filter, Context.RECEIVER_EXPORTED);
        else
            registerReceiver(updateReceiver, filter);
        updateReceiverRegistered = true;
    }

    private void downloadUpdate(String tag) {
        // Already downloaded but waiting on install permission / installer?
        String pendingFile = prefs.getString("pending_install_file", "");
        if (!pendingFile.isEmpty()) {
            File f = updateFile(pendingFile);
            if (f != null && f.exists() && f.length() > 0) {
                openInstaller(f);
                return;
            }
            prefs.edit().remove("pending_install_file").apply();
        }
        long existingId = prefs.getLong("update_download_id", -1);
        if (existingId != -1) {
            int[] st = queryUpdateDownload(existingId);
            if (st != null && (st[0] == DownloadManager.STATUS_PENDING
                    || st[0] == DownloadManager.STATUS_RUNNING
                    || st[0] == DownloadManager.STATUS_PAUSED)) {
                toast("⬇️ Update already downloading… "
                    + (st[2] > 0 ? (st[1] * 100 / st[2]) + "%" : ""));
                pollUpdateProgress(existingId);
                return;
            }
            if (st != null && st[0] == DownloadManager.STATUS_SUCCESSFUL) {
                handleUpdateDownloadComplete(existingId);
                return;
            }
            prefs.edit().remove("update_download_id").apply();
        }
        String safeTag = tag.replaceAll("[^A-Za-z0-9._-]", "");
        if (safeTag.isEmpty()) safeTag = "latest";
        String fileName = "DexBrowser-" + safeTag + ".apk";
        File old = updateFile(fileName);
        if (old != null && old.exists()) old.delete();
        try {
            // Cache-bust with the release tag: the bare APK URL is cached
            // by Cloudflare (max-age=14400), so without ?v=<tag> an update
            // can download the previous version's APK and "install"
            // successfully while the version stays unchanged.
            DownloadManager.Request r = new DownloadManager.Request(
                Uri.parse(UPDATE_APK_URL + "?v=" + safeTag));
            r.setMimeType("application/vnd.android.package-archive");
            r.setTitle("DexBrowser " + tag);
            r.setDescription("Downloading DexBrowser update…");
            r.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            r.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI
                | DownloadManager.Request.NETWORK_MOBILE);
            r.setAllowedOverRoaming(true);
            r.setDestinationInExternalFilesDir(
                this, Environment.DIRECTORY_DOWNLOADS, fileName);
            long id = ((DownloadManager) getSystemService(DOWNLOAD_SERVICE))
                .enqueue(r);
            prefs.edit()
                .putLong("update_download_id", id)
                .putString("update_download_file", fileName)
                .putString("update_download_tag", tag)
                .apply();
            toast("⬇️ Downloading DexBrowser " + tag + "… 0%");
            pollUpdateProgress(id);
        } catch (Exception e) {
            toast("⬇️ Update download failed — please try again");
        }
    }

    // Returns {status, bytesDownloaded, totalBytes, reason} or null.
    private int[] queryUpdateDownload(long id) {
        Cursor c = null;
        try {
            DownloadManager dm =
                (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            c = dm.query(new DownloadManager.Query().setFilterById(id));
            if (c != null && c.moveToFirst()) {
                return new int[]{
                    c.getInt(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_STATUS)),
                    (int) c.getLong(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    (int) c.getLong(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                    c.getInt(c.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_REASON))
                };
            }
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return null;
    }

    private void pollUpdateProgress(final long id) {
        if (updatePolling) return;
        updatePolling = true;
        new Thread(() -> {
            int lastMilestone = 0;
            try {
                while (prefs.getLong("update_download_id", -1) == id) {
                    int[] st = queryUpdateDownload(id);
                    if (st == null) break;
                    if (st[0] == DownloadManager.STATUS_SUCCESSFUL
                            || st[0] == DownloadManager.STATUS_FAILED) {
                        runOnUiThread(() -> handleUpdateDownloadComplete(id));
                        break;
                    }
                    if (st[2] > 0) {
                        int pct = st[1] * 100 / st[2];
                        int milestone = pct >= 75 ? 75
                            : pct >= 50 ? 50 : pct >= 25 ? 25 : 0;
                        if (milestone > lastMilestone) {
                            lastMilestone = milestone;
                            final int m = milestone;
                            runOnUiThread(() -> toast(
                                "⬇️ Downloading update… " + m + "%"));
                        }
                    }
                    Thread.sleep(700);
                }
            } catch (Exception ignored) {
            } finally {
                updatePolling = false;
            }
        }).start();
    }

    private void handleUpdateDownloadComplete(long id) {
        if (prefs.getLong("update_download_id", -1) != id) return;
        int[] st = queryUpdateDownload(id);
        if (st == null) return;
        if (st[0] == DownloadManager.STATUS_SUCCESSFUL) {
            String fileName = prefs.getString("update_download_file", "");
            File f = fileName.isEmpty() ? null : updateFile(fileName);
            prefs.edit().remove("update_download_id").apply();
            if (f != null && f.exists() && f.length() > 0) {
                prefs.edit().putString("pending_install_file",
                    fileName).apply();
                toast("✅ Download complete — opening installer…");
                openInstaller(f);
            } else {
                toast("⬇️ Update download failed — please try again");
            }
        } else if (st[0] == DownloadManager.STATUS_FAILED) {
            prefs.edit().remove("update_download_id").apply();
            toast("⬇️ Update download failed (reason " + st[3]
                + ") — please try again");
        }
    }

    // Verify a downloaded update APK before the installer ever sees it:
    // same package name, same signing certificate as the installed app,
    // and a higher versionCode (no downgrades). Anything else is
    // rejected, so a tampered/replaced file on the server cannot be
    // installed as a DexBrowser update.
    private boolean verifyUpdateApk(File apk) {
        try {
            PackageManager pm = getPackageManager();
            int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
            PackageInfo archive = pm.getPackageArchiveInfo(
                apk.getAbsolutePath(), flags);
            if (archive == null || !getPackageName().equals(archive.packageName))
                return false;
            PackageInfo installed = pm.getPackageInfo(getPackageName(), flags);
            long archiveCode = Build.VERSION.SDK_INT >= 28
                ? archive.getLongVersionCode() : archive.versionCode;
            long installedCode = Build.VERSION.SDK_INT >= 28
                ? installed.getLongVersionCode() : installed.versionCode;
            if (archiveCode <= installedCode) return false;
            Set<String> archiveCerts = certHashes(archive);
            Set<String> installedCerts = certHashes(installed);
            return !archiveCerts.isEmpty()
                && installedCerts.containsAll(archiveCerts);
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressWarnings("deprecation") // pre-28 signatures fallback
    private Set<String> certHashes(PackageInfo info) throws Exception {
        Set<String> out = new HashSet<>();
        Signature[] sigs;
        if (Build.VERSION.SDK_INT >= 28 && info.signingInfo != null)
            sigs = info.signingInfo.getApkContentsSigners();
        else
            sigs = info.signatures;
        if (sigs == null) return out;
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        for (Signature sig : sigs) {
            StringBuilder hex = new StringBuilder();
            for (byte b : md.digest(sig.toByteArray()))
                hex.append(String.format("%02x", b));
            out.add(hex.toString());
        }
        return out;
    }

    private void openInstaller(File apk) {
        if (!verifyUpdateApk(apk)) {
            prefs.edit().remove("pending_install_file").apply();
            toast("\u26a0\ufe0f Update rejected: signature/package/version check failed");
            return;
        }
        if (Build.VERSION.SDK_INT >= 26
                && !getPackageManager().canRequestPackageInstalls()) {
            prefs.edit().putString("pending_install_file",
                apk.getName()).apply();
            awaitingInstallPermission = true;
            toast("Allow DexBrowser to install updates, then come back");
            try {
                startActivity(new Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                toast("Open Settings → Apps → DexBrowser → "
                    + "Install unknown apps, allow it, then tap Download again");
            }
            return;
        }
        awaitingInstallPermission = false;
        prefs.edit().remove("pending_install_file").apply();
        Uri uri = Uri.parse("content://" + getPackageName()
            + ".fileprovider/updates/" + Uri.encode(apk.getName()));
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(uri,
            "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_ACTIVITY_NEW_TASK);
        install.setClipData(ClipData.newUri(
            getContentResolver(), "DexBrowser update", uri));
        try {
            startActivity(install);
        } catch (Exception e) {
            prefs.edit().putString("pending_install_file",
                apk.getName()).apply();
            toast("Could not open installer — tap Download to try again");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (awaitingInstallPermission) {
            if (Build.VERSION.SDK_INT < 26
                    || getPackageManager().canRequestPackageInstalls()) {
                String pendingFile =
                    prefs.getString("pending_install_file", "");
                File f = pendingFile.isEmpty()
                    ? null : updateFile(pendingFile);
                if (f != null && f.exists() && f.length() > 0) {
                    openInstaller(f);
                    return;
                }
                awaitingInstallPermission = false;
            } else {
                awaitingInstallPermission = false;
                toast("Install permission not allowed — tap Download "
                    + "again after allowing it");
                return;
            }
        }
        // Download finished (or is still running) while we were away?
        long id = prefs.getLong("update_download_id", -1);
        if (id != -1) {
            int[] st = queryUpdateDownload(id);
            if (st != null && (st[0] == DownloadManager.STATUS_SUCCESSFUL
                    || st[0] == DownloadManager.STATUS_FAILED))
                handleUpdateDownloadComplete(id);
            else if (st != null)
                pollUpdateProgress(id);
        }
        checkForUpdates(false);
    }

    // Release notes are Markdown on GitHub; strip the markup so the
    // in-app "What's new / Fixed" list reads cleanly. Capped so a huge
    // release body cannot bloat the dialog (it scrolls anyway).
    private String cleanChangelog(String body) {
        if (body == null) return "";
        String t = body.replace("\r\n", "\n")
            .replaceAll("(?m)^#{1,6}\\s*", "")
            .replaceAll("\\*\\*([^*]+)\\*\\*", "$1")
            .replaceAll("__([^_]+)__", "$1")
            .replaceAll("\\[([^\\]]+)\\]\\([^)]+\\)", "$1")
            .replaceAll("`([^`]+)`", "$1")
            .replaceAll("(?m)^\\s*[-*+]\\s+", "• ")
            .trim();
        if (t.length() > 4000) t = t.substring(0, 4000).trim() + "\n…";
        return t;
    }

    // ---------- Feedback ----------
    // Primary: sends directly in-app to the creator (server forwards it
    // to his Telegram bot; no token in the app). Fallbacks: prefilled
    // GitHub issue, or Telegram channel (text copied, ready to paste).
    private static final String FEEDBACK_URL =
        "https://dexterbots.eu.cc/dex-browser/feedback";
    private void showFeedback() {
        EditText input = new EditText(this);
        styleInput(input);
        input.setHint("Describe the problem or your suggestion…\n"
            + "e.g. DNS stops working after switching profile");
        input.setMinLines(4);
        input.setGravity(Gravity.TOP);
        int pad = dp(20);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, dp(8), pad, dp(4));
        box.addView(input);
        dialog()
            .setTitle("Send feedback").setIcon(R.drawable.ic_menu_feedback)
            .setMessage("Found a problem or want a feature? Tap Send — "
                + "it goes straight to the creator.")
            .setView(box)
            .setPositiveButton("🚀 Send", (d, i) ->
                sendFeedbackDirect(input.getText().toString().trim()))
            .setNeutralButton("🐙 GitHub", (d, i) ->
                openFeedbackIssue(input.getText().toString().trim()))
            .setNegativeButton("✈️ Telegram", (d, i) -> {
                String text = input.getText().toString().trim();
                if (!text.isEmpty()) {
                    ClipboardManager cm = (ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(
                        ClipData.newPlainText("DexBrowser feedback", text));
                    toast("Feedback copied — paste it in Telegram");
                }
                newTab("https://t.me/DexterBotsHub");
            })
            .show();
    }

    private void sendFeedbackDirect(String text) {
        if (text.length() < 3) { toast("Write a little more first"); return; }
        toast("Sending…");
        new Thread(() -> {
            boolean ok = false;
            try {
                JSONObject body = new JSONObject();
                body.put("text", text);
                body.put("version", APP_VERSION);
                body.put("device", Build.MANUFACTURER + " " + Build.MODEL
                    + " · Android " + Build.VERSION.RELEASE);
                HttpURLConnection c = (HttpURLConnection)
                    new URL(FEEDBACK_URL).openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(15000);
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                c.getOutputStream().write(body.toString().getBytes("UTF-8"));
                ok = c.getResponseCode() == 200;
                c.disconnect();
            } catch (Exception ignored) {}
            final boolean sent = ok;
            runOnUiThread(() -> {
                if (sent) showThanksAnimation();
                else toast("Could not send — try GitHub or Telegram");
            });
        }).start();
    }

    // Premium thank-you: animated checkmark, floating hearts, confetti.
    private void showThanksAnimation() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(gradientBg());
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        TextView check = new TextView(this);
        check.setText("✓");
        check.setTextSize(72);
        check.setTextColor(themeAccent());
        check.setGravity(Gravity.CENTER);
        TextView heart = new TextView(this);
        heart.setText("💖");
        heart.setTextSize(54);
        heart.setGravity(Gravity.CENTER);
        TextView msg = new TextView(this);
        msg.setText("Thanks for everything 💖\n"
            + "Your feedback reached the creator.");
        msg.setTextSize(20);
        msg.setTextColor(themeFg());
        msg.setTypeface(appFont(true));
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(dp(24), dp(12), dp(24), dp(24));
        center.addView(check);
        center.addView(heart);
        center.addView(msg);
        root.addView(center, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        Random rnd = new Random();
        String[] glyphs = {"💖", "💗", "✨", "●", "●", "💛"};
        int[] colors = {0xFFFF5C8A, 0xFFFFC94D, 0xFF4DD8FF,
            0xFF2EE66B, 0xFFB78CFF, 0xFFFF8A5C};
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        for (int i = 0; i < 36; i++) {
            TextView p = new TextView(this);
            p.setText(glyphs[i % glyphs.length]);
            p.setTextSize(14 + rnd.nextInt(18));
            p.setTextColor(colors[i % colors.length]);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = rnd.nextInt(Math.max(1, w - dp(40)));
            lp.topMargin = h / 2 + rnd.nextInt(h / 3);
            root.addView(p, lp);
            p.setAlpha(0f);
            p.animate().alpha(1f)
                .translationY(-(h / 3f + rnd.nextInt(h / 3)))
                .translationX((rnd.nextInt(121) - 60) * getResources()
                    .getDisplayMetrics().density)
                .rotation(rnd.nextInt(181) - 90)
                .setStartDelay(rnd.nextInt(500))
                .setDuration(1600 + rnd.nextInt(600)).start();
        }
        AlertDialog dialog = dialog()
            .setView(root).create();
        dialog.show();
        check.setScaleX(0f); check.setScaleY(0f);
        check.animate().scaleX(1f).scaleY(1f).rotation(360f)
            .setDuration(700).start();
        heart.setScaleX(0f); heart.setScaleY(0f);
        heart.animate().scaleX(1.25f).scaleY(1.25f)
            .setStartDelay(350).setDuration(450)
            .withEndAction(() -> heart.animate()
                .scaleX(1f).scaleY(1f).setDuration(300).start())
            .start();
        msg.setAlpha(0f); msg.setTranslationY(dp(30));
        msg.animate().alpha(1f).translationY(0f)
            .setStartDelay(500).setDuration(600).start();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            root.animate().alpha(0f).setDuration(350)
                .withEndAction(dialog::dismiss).start();
        }, 2200);
    }

    private void openFeedbackIssue(String text) {
        String title = text.isEmpty() ? "DexBrowser feedback"
            : text.split("\n")[0].trim();
        if (title.length() > 80) title = title.substring(0, 80).trim() + "…";
        String body = (text.isEmpty() ? "(describe the problem here)" : text)
            + "\n\n---\nApp version: " + APP_VERSION
            + "\nAndroid: " + Build.VERSION.RELEASE
            + " (API " + Build.VERSION.SDK_INT + ")"
            + "\nDevice: " + Build.MANUFACTURER + " " + Build.MODEL;
        try {
            newTab("https://github.com/XDOTDEX/dex-browser/issues/new?title="
                + URLEncoder.encode(title, "UTF-8")
                + "&body=" + URLEncoder.encode(body, "UTF-8"));
        } catch (Exception e) {
            newTab("https://github.com/XDOTDEX/dex-browser/issues/new");
        }
    }

    // Numeric dotted compare, ignoring a leading "v": v1.2 > v1.10? No —
    // segments compare as numbers, so 1.10 > 1.2. Missing segments = 0.
    private boolean isNewerVersion(String latest, String current) {
        String[] a = latest.replaceFirst("^[vV]", "").split("[^0-9]+");
        String[] b = current.replaceFirst("^[vV]", "").split("[^0-9]+");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length && !a[i].isEmpty() ? Integer.parseInt(a[i]) : 0;
            int y = i < b.length && !b[i].isEmpty() ? Integer.parseInt(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    // ---------- Clear data (normal clear NEVER removes logins) ----------
    // Three levels, all scoped to the active profile's tabs:
    //  1. Cache only        — logins/cookies/passwords kept
    //  2. Browsing data     — cache + history + form data, logins kept
    //  3. Everything        — also cookies/storage/passwords (explicit,
    //                         confirmed): accounts in this profile log out.
    // Other profiles are never touched by any level.

    private void showClearData() {
        String[] options = {
            "🧹 Clear cache only\nFrees space. Logins, cookies & passwords stay.",
            "🗑️ Clear browsing data\nCache + history + form data. Logins & passwords stay.",
            "⚠️ Clear everything incl. logins\nCookies, storage & passwords for profile “"
                + activeProfileLabel() + "”. Accounts will log out."};
        dialog().setTitle("Clear data").setIcon(R.drawable.ic_menu_clear)
            .setAdapter(cLightAdapter(options), (d, i) -> {
                if (i == 0) clearCacheOnly();
                else if (i == 1) clearBrowsingData();
                else confirmClearEverything();
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void clearCacheOnly() {
        for (WebView w : tabs) w.clearCache(true);
        toast("🧹 Cache cleared — logins kept");
    }

    private void clearBrowsingData() {
        for (WebView w : tabs) {
            w.clearCache(true);
            w.clearHistory();
            w.clearFormData();
        }
        writeList("history", new ArrayList<>());
        // Cookies, site storage and saved passwords are NOT touched,
        // so every account/site login in this profile stays signed in.
        toast("🗑️ Browsing data cleared — logins kept");
    }

    private void confirmClearEverything() {
        dialog()
            .setTitle("⚠️ Clear everything?")
            .setMessage("This removes cookies, site storage, form data and saved "
                + "passwords for profile “" + activeProfileLabel() + "” only.\n\n"
                + "All accounts/sites in this profile will be logged out. "
                + "Other profiles are not affected. This cannot be undone.")
            .setPositiveButton("Clear everything", (d, i) -> clearEverything())
            .setNegativeButton("Cancel", null).show();
    }

    private void clearEverything() {
        activeCookieManager().removeAllCookies(null);
        activeCookieManager().flush();
        activeWebStorage().deleteAllData();
        for (WebView w : tabs) {
            w.clearCache(true);
            w.clearHistory();
            w.clearFormData();
            w.clearSslPreferences();
            // Leave no logged-in page on screen (or able to re-save its
            // session) after the wipe.
            w.loadUrl(HOME);
        }
        writeList("history", new ArrayList<>());
        toast("⚠️ Everything cleared — profile “" + activeProfileLabel() + "” logged out");
    }


    // ---------- Profiles (unlimited isolated containers, e.g. one Gmail each) ----------

    private boolean profilesSupported() {
        return WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
    }

    private String cleanLabel(String label) {
        String l = label == null ? "" : label.replace("\n", " ").replace("\t", " ").trim();
        if (l.length() > 40) l = l.substring(0, 40).trim();
        return l.isEmpty() ? "Profile" : l;
    }

    private void ensureDefaultProfile() {
        for (String[] pr : profiles)
            if (pr[0].equals(Profile.DEFAULT_PROFILE_NAME)) return;
        profiles.add(0, new String[]{Profile.DEFAULT_PROFILE_NAME, "Default"});
    }

    private boolean profileExists(String id) {
        for (String[] pr : profiles) if (pr[0].equals(id)) return true;
        return false;
    }

    private String activeProfileLabel() {
        for (String[] pr : profiles) if (pr[0].equals(activeProfileId)) return pr[1];
        return "Default";
    }

    private void loadProfiles() {
        profiles.clear();
        try {
            JSONArray arr = new JSONArray(prefs.getString("profiles_json", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "").trim();
                if (!id.isEmpty() && !profileExists(id))
                    profiles.add(new String[]{id, cleanLabel(o.optString("label", id))});
            }
        } catch (Exception ignored) {}
        ensureDefaultProfile();
        activeProfileId = prefs.getString("active_profile_id", Profile.DEFAULT_PROFILE_NAME);
        if (!profileExists(activeProfileId)) activeProfileId = Profile.DEFAULT_PROFILE_NAME;
        if (!profilesSupported()) activeProfileId = Profile.DEFAULT_PROFILE_NAME;
        saveProfiles();
    }

    private void saveProfiles() {
        try {
            JSONArray arr = new JSONArray();
            for (String[] pr : profiles)
                arr.put(new JSONObject().put("id", pr[0]).put("label", pr[1]));
            prefs.edit().putString("profiles_json", arr.toString())
                    .putString("active_profile_id", activeProfileId).apply();
        } catch (Exception ignored) {}
    }

    private CookieManager activeCookieManager() {
        if (profilesSupported()) {
            try {
                return ProfileStore.getInstance()
                        .getOrCreateProfile(activeProfileId).getCookieManager();
            } catch (Exception ignored) {}
        }
        return CookieManager.getInstance();
    }

    private WebStorage activeWebStorage() {
        if (profilesSupported()) {
            try {
                return ProfileStore.getInstance()
                        .getOrCreateProfile(activeProfileId).getWebStorage();
            } catch (Exception ignored) {}
        }
        return WebStorage.getInstance();
    }

    private void saveTabs() {
        if (tabs.isEmpty() || activeProfileId == null) return;
        StringBuilder sb = new StringBuilder();
        for (WebView w : tabs) {
            String u = w.getUrl();
            sb.append(u == null ? HOME : u).append("\n");
        }
        prefs.edit().putString("tabs_" + activeProfileId, sb.toString())
                .putInt("tab_current_" + activeProfileId, current).apply();
    }

    private void restoreTabs() {
        List<Bundle> states = savedTabStates.remove(activeProfileId);
        if (states != null && !states.isEmpty()) {
            for (Bundle state : states) {
                WebView w = makeWebView();
                tabs.add(w);
                if (w.restoreState(state) == null) w.loadUrl(HOME);
            }
            Integer cur = savedTabCurrent.remove(activeProfileId);
            current = Math.min(Math.max(0, cur == null ? 0 : cur), tabs.size() - 1);
            showCurrent();
            return;
        }
        String raw = prefs.getString("tabs_" + activeProfileId, "");
        List<String> urls = new ArrayList<>();
        if (!raw.isEmpty()) for (String u : raw.split("\n"))
            if (!u.trim().isEmpty() && urls.size() < 20) urls.add(u.trim());
        if (urls.isEmpty()) urls.add(HOME);
        for (String u : urls) {
            WebView w = makeWebView();
            tabs.add(w);
            w.loadUrl(u);
        }
        current = Math.min(Math.max(0,
                prefs.getInt("tab_current_" + activeProfileId, 0)), tabs.size() - 1);
        showCurrent();
    }

    /** Destroy all tab WebViews and recreate them under the active profile. */
    private void rebuildTabs() {
        hideFullscreenView();
        for (WebView w : tabs) w.destroy();
        tabs.clear();
        container.removeAllViews();
        restoreTabs();
    }

    private void switchProfile(String id) {
        if (id.equals(activeProfileId)) { toast("Already on " + activeProfileLabel()); return; }
        if (!profilesSupported()) {
            toast("Profiles need a newer Android System WebView / Chrome. Please update it.");
            return;
        }
        saveTabs();
        captureTabStates();
        activeProfileId = id;
        saveProfiles();
        rebuildTabs();
        toast("👤 " + activeProfileLabel());
    }

    private void showProfiles() {
        if (!profilesSupported()) {
            toast("Profiles need a newer Android System WebView / Chrome. Please update it.");
            return;
        }
        String[] names = new String[profiles.size()];
        for (int i = 0; i < profiles.size(); i++)
            names[i] = (profiles.get(i)[0].equals(activeProfileId) ? "● " : "○ ")
                    + profiles.get(i)[1];
        dialog()
            .setTitle("Profiles (" + profiles.size() + ") — unlimited").setIcon(R.drawable.ic_menu_profiles)
            .setAdapter(cLightAdapter(names), (d, i) -> showProfileOptions(i))
            .setPositiveButton("＋ Add profile", (d, i) -> addProfileDialog())
            .setNegativeButton("Close", null).show();
    }

    private void showProfileOptions(int index) {
        String[] pr = profiles.get(index);
        boolean isDefault = pr[0].equals(Profile.DEFAULT_PROFILE_NAME);
        String[] options = isDefault
                ? new String[]{"Switch to this profile", "Rename"}
                : new String[]{"Switch to this profile", "Rename", "Delete profile & its logins"};
        dialog().setTitle("👤 " + pr[1])
            .setAdapter(cLightAdapter(options), (d, i) -> {
                if (i == 0) switchProfile(pr[0]);
                else if (i == 1) renameProfileDialog(index);
                else confirmDeleteProfile(index);
            }).setNegativeButton("Cancel", null).show();
    }

    private void addProfileDialog() {
        EditText e = new EditText(this);
        styleInput(e);
        e.setHint("Profile name (e.g. Gmail 1) — leave empty for auto name");
        e.setSingleLine(true);
        dialog().setTitle("＋ Add profile").setView(e)
            .setPositiveButton("Create", (d, i) -> {
                String label = e.getText().toString().trim();
                if (label.isEmpty()) {
                    int n = profiles.size();
                    do { n++; label = "Profile " + n; }
                    while (labelExists(label));
                }
                label = cleanLabel(label);
                String id = "dex_profile_" + System.currentTimeMillis();
                profiles.add(new String[]{id, label});
                saveProfiles();
                switchProfile(id);
            }).setNegativeButton("Cancel", null).show();
    }

    private boolean labelExists(String label) {
        for (String[] pr : profiles) if (pr[1].equalsIgnoreCase(label)) return true;
        return false;
    }

    private void renameProfileDialog(int index) {
        EditText e = new EditText(this);
        styleInput(e);
        e.setText(profiles.get(index)[1]);
        e.setSingleLine(true);
        e.setSelection(e.getText().length());
        dialog().setTitle("Rename profile").setView(e)
            .setPositiveButton("Save", (d, i) -> {
                profiles.get(index)[1] = cleanLabel(e.getText().toString());
                saveProfiles();
                toast("Renamed to " + profiles.get(index)[1]);
                if (profiles.get(index)[0].equals(activeProfileId)) web().reload();
            }).setNegativeButton("Cancel", null).show();
    }

    private void confirmDeleteProfile(int index) {
        String[] pr = profiles.get(index);
        dialog().setTitle("Delete " + pr[1] + "?")
            .setMessage("This deletes this profile's cookies, storage and logins (e.g. its Gmail). This cannot be undone.")
            .setPositiveButton("Delete", (d, i) -> deleteProfile(index))
            .setNegativeButton("Cancel", null).show();
    }

    private void deleteProfile(int index) {
        String id = profiles.get(index)[0];
        String label = profiles.get(index)[1];
        if (id.equals(activeProfileId)) switchProfile(Profile.DEFAULT_PROFILE_NAME);
        profiles.remove(index);
        savedTabStates.remove(id);
        savedTabCurrent.remove(id);
        prefs.edit().remove("tabs_" + id).remove("tab_current_" + id).apply();
        saveProfiles();
        boolean deleted = false;
        try { deleted = ProfileStore.getInstance().deleteProfile(id); }
        catch (Exception ignored) {}
        if (deleted) {
            toast("Deleted profile " + label);
        } else {
            // Profile was loaded this session; AndroidX refuses to delete it
            // until restart. Queue it and delete on next app start.
            Set<String> pending = new HashSet<>(
                    prefs.getStringSet("pending_delete_profiles", new HashSet<>()));
            pending.add(id);
            prefs.edit().putStringSet("pending_delete_profiles", pending).apply();
            toast("Profile " + label + " will be fully deleted on next app restart");
        }
    }

    private void deletePendingProfiles() {
        if (!profilesSupported()) return;
        Set<String> pending = prefs.getStringSet("pending_delete_profiles", null);
        if (pending == null || pending.isEmpty()) return;
        Set<String> left = new HashSet<>();
        for (String id : pending) {
            if (profileExists(id)) continue;  // recreated/imported again; keep it
            try {
                if (!ProfileStore.getInstance().deleteProfile(id)) left.add(id);
            } catch (Exception e) { left.add(id); }
        }
        prefs.edit().putStringSet("pending_delete_profiles", left).apply();
    }

    // ---------- Settings backup: export / import (JSON using Storage Access Framework) ----------

    private void exportSettings() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "dexbrowser-backup.json");
        try { startActivityForResult(i, REQ_EXPORT); }
        catch (Exception e) { toast("No file picker available"); }
    }

    private void importSettings() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"application/json", "text/plain", "application/octet-stream"});
        try { startActivityForResult(i, REQ_IMPORT); }
        catch (Exception e) { toast("No file picker available"); }
    }

    private JSONArray listToJson(String key) throws Exception {
        JSONArray arr = new JSONArray();
        for (String[] e : readList(key))
            arr.put(new JSONObject().put("title", e[0]).put("url", e[1]));
        return arr;
    }

    private String buildBackupJson() throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "DexBrowser");
        root.put("version", BACKUP_VERSION);
        root.put("exportedAt", System.currentTimeMillis());
        // All SharedPreferences, type-tagged so values restore exactly.
        JSONObject prefJson = new JSONObject();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            // Never export the proxy password (plaintext legacy key or
            // Keystore-encrypted value -- the key is device-bound anyway).
            if (e.getKey().equals("proxy_pass")
                    || e.getKey().equals("proxy_pass_enc")) continue;
            Object v = e.getValue();
            JSONObject item = new JSONObject();
            if (v instanceof Boolean) { item.put("t", "boolean"); item.put("v", v); }
            else if (v instanceof Integer) { item.put("t", "int"); item.put("v", v); }
            else if (v instanceof Long) { item.put("t", "long"); item.put("v", v); }
            else if (v instanceof Float) { item.put("t", "float"); item.put("v", ((Float) v).doubleValue()); }
            else if (v instanceof Set) {
                item.put("t", "stringset");
                JSONArray a = new JSONArray();
                for (Object o : (Set<?>) v) a.put(String.valueOf(o));
                item.put("v", a);
            } else { item.put("t", "string"); item.put("v", String.valueOf(v)); }
            prefJson.put(e.getKey(), item);
        }
        root.put("prefs", prefJson);
        JSONArray profArr = new JSONArray();
        for (String[] pr : profiles)
            profArr.put(new JSONObject().put("id", pr[0]).put("label", pr[1]));
        root.put("profiles", profArr);
        root.put("activeProfileId", activeProfileId);
        root.put("bookmarks", listToJson("bookmarks"));
        root.put("history", listToJson("history"));
        return root.toString(2);
    }

    private int restoreList(JSONArray arr, String key) throws Exception {
        List<String[]> list = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String url = o.optString("url", "").trim();
            if (url.isEmpty()) continue;
            String title = o.optString("title", url);
            list.add(new String[]{title, url});
        }
        if (key.equals("history")) while (list.size() > 200) list.remove(list.size() - 1);
        writeList(key, list);
        return list.size();
    }

    private void applyBackupJson(String text) throws Exception {
        JSONObject root = new JSONObject(text);
        String app = root.optString("app", "");
        if (!app.isEmpty() && !app.equals("DexBrowser"))
            throw new Exception("Not a DexBrowser backup");
        int version = root.optInt("version", 0);
        if (version < 1) throw new Exception("Missing backup version");
        if (version > BACKUP_VERSION) throw new Exception("Backup is from a newer version");

        boolean oldNight = night;
        String oldFont = fontName();
        SharedPreferences.Editor ed = prefs.edit();
        int prefCount = 0;
        JSONObject prefJson = root.optJSONObject("prefs");
        if (prefJson != null) {
            Iterator<String> keys = prefJson.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                if (k.equals("proxy_pass") || k.equals("proxy_pass_enc"))
                    continue; // proxy password never travels in a backup
                JSONObject item = prefJson.optJSONObject(k);
                if (item == null) continue;
                String t = item.optString("t", "string");
                switch (t) {
                    case "boolean": ed.putBoolean(k, item.optBoolean("v")); break;
                    case "int": ed.putInt(k, item.optInt("v")); break;
                    case "long": ed.putLong(k, item.optLong("v")); break;
                    case "float": ed.putFloat(k, (float) item.optDouble("v")); break;
                    case "stringset": {
                        Set<String> set = new HashSet<>();
                        JSONArray a = item.optJSONArray("v");
                        if (a != null) for (int i = 0; i < a.length(); i++) set.add(a.optString(i));
                        ed.putStringSet(k, set); break; }
                    default: ed.putString(k, item.optString("v", "")); break;
                }
                prefCount++;
            }
        }
        ed.commit();

        int profileCount = -1;
        boolean profileChanged = false;
        JSONArray profArr = root.optJSONArray("profiles");
        if (profArr != null) {
            List<String[]> imported = new ArrayList<>();
            for (int i = 0; i < profArr.length(); i++) {
                JSONObject o = profArr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "").trim();
                if (id.isEmpty()) continue;
                boolean dup = false;
                for (String[] e : imported) if (e[0].equals(id)) dup = true;
                if (!dup) imported.add(new String[]{id, cleanLabel(o.optString("label", id))});
            }
            if (!imported.isEmpty()) {
                profiles.clear(); profiles.addAll(imported);
                ensureDefaultProfile();
                String wantActive = root.optString("activeProfileId", "");
                String newProfileId = profileExists(wantActive)
                        ? wantActive : profiles.get(0)[0];
                profileChanged = !newProfileId.equals(activeProfileId);
                if (profileChanged) {
                    // Live tabs belong to the old profile: save them
                    // under its id before switching (as switchProfile
                    // does), never capture them under the new profile.
                    saveTabs();
                    captureTabStates();
                }
                activeProfileId = newProfileId;
                // Imported tabs win: drop this profile's stale
                // in-memory tab states from earlier in the session.
                savedTabStates.remove(newProfileId);
                savedTabCurrent.remove(newProfileId);
                saveProfiles();
                profileCount = profiles.size();
            }
        }
        int bookmarkCount = -1, historyCount = -1;
        JSONArray bookmarks = root.optJSONArray("bookmarks");
        if (bookmarks != null) bookmarkCount = restoreList(bookmarks, "bookmarks");
        JSONArray history = root.optJSONArray("history");
        if (history != null) historyCount = restoreList(history, "history");

        // Apply restored settings immediately.
        night = prefs.getBoolean("night", false);
        desktop = prefs.getBoolean("desktop", false);
        adblock = prefs.getBoolean("adblock", true);
        blockAdult = prefs.getBoolean("block_adult", false);
        antiTrack = prefs.getBoolean("anti_track", true);
        locationOn = prefs.getBoolean("location_on", false);
        newsFeed = prefs.getBoolean("news_feed", true);
        applyNetwork(false);
        for (WebView w : tabs) {
            applyUa(w.getSettings());
            if (Build.VERSION.SDK_INT >= 29)
                w.getSettings().setForceDark(night ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
        }
        String msg = "Imported: " + prefCount + " settings"
                + (profileCount >= 0 ? ", " + profileCount + " profiles" : "")
                + (bookmarkCount >= 0 ? ", " + bookmarkCount + " bookmarks" : "")
                + (historyCount >= 0 ? ", " + historyCount + " history" : "");
        toast(msg);
        if (night != oldNight || !fontName().equals(oldFont)) {
            // Rebuild UI colours/font. On a profile change the old
            // tabs were already saved under the old id above, so
            // onSaveInstanceState must not capture them under the new
            // profile; the new profile loads its own saved tabs.
            suppressSaveTabs = true;
            if (profileChanged) suppressCaptureTabStates = true;
            recreate();
        } else if (profileChanged) {
            rebuildTabs();  // new profile loads its own saved tabs
        } else {
            captureTabStates(); rebuildTabs();  // same profile: keep live tabs
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER) {
            ValueCallback<Uri[]> cb = fileChooserCallback;
            fileChooserCallback = null;
            if (cb == null) return;
            // parseResult handles single Uri and ClipData (multiple
            // selection); returns null when the user cancelled.
            Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            if (results != null) {
                for (Uri uri : results) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {
                        // Temporary grant from the picker is enough for upload.
                    }
                }
            }
            cb.onReceiveValue(results);
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_EXPORT) {
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new Exception("Cannot open file");
                out.write(buildBackupJson().getBytes("UTF-8"));
                out.flush();
                toast("Settings exported: " + readList("bookmarks").size() + " bookmarks, "
                        + readList("history").size() + " history");
            } catch (Exception e) {
                toast("Export failed: " + e.getMessage());
            }
        } else if (requestCode == REQ_IMPORT) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new Exception("Cannot open file");
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int n;
                while ((n = in.read(chunk)) > 0) {
                    buf.write(chunk, 0, n);
                    if (buf.size() > 10 * 1024 * 1024) throw new Exception("File too large");
                }
                applyBackupJson(buf.toString("UTF-8"));
            } catch (Exception e) {
                toast("Import failed: " + (e.getMessage() == null ? "bad backup file" : e.getMessage()));
            }
        }
    }

    @Override protected void onPause() { super.onPause(); if (!suppressSaveTabs) saveTabs(); }

    @Override public void onBackPressed() {
        if (!handleBack()) super.onBackPressed();
    }
    @Override protected void onDestroy() {
        hideFullscreenView();
        if (fileChooserCallback != null) {
            fileChooserCallback.onReceiveValue(null);
            fileChooserCallback = null;
        }
        if (pendingMediaRequest != null) {
            pendingMediaRequest.deny();
            pendingMediaRequest = null;
        }
        if (updateReceiverRegistered) {
            try { unregisterReceiver(updateReceiver); } catch (Exception ignored) {}
            updateReceiverRegistered = false;
        }
        stopDnsProxy();
        for (WebView w : tabs) w.destroy();
        super.onDestroy();
    }
}
