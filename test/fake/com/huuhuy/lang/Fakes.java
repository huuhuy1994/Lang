package com.huuhuy.lang;
class Compat { static final String TAG="t"; static String pd="abc.dns.nextdns.io"; static String privateDns(android.content.Context c){return pd;} }
class LangVpnService { static LangVpnService current; void onActivity(boolean b){} void refreshNotification(){} static String warned; void warn(String h,String b){warned=h+"="+b;} }
class LangTile { static void refresh(android.content.Context c){} }
class WebFilter { static int n; static void changed(){n++;} }
