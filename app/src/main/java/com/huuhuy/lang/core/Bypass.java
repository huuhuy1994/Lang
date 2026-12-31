package com.huuhuy.lang.core;

import java.util.Arrays;

/** Các máy chủ DNS công cộng mà ứng dụng hay ghi cứng để né bộ lọc của máy. */
public final class Bypass {
    /** Dẫn những địa chỉ này vào app: cổng 53 được trả lời và lọc như thường, cổng mã hoá bị từ chối. */
    public static final String[] IPV4 = {
            "8.8.8.8", "8.8.4.4", "1.1.1.1", "1.0.0.1", "1.1.1.2", "1.0.0.2", "1.1.1.3", "1.0.0.3",
            "9.9.9.9", "149.112.112.112", "208.67.222.222", "208.67.220.220",
            "94.140.14.14", "94.140.15.15", "223.5.5.5", "223.6.6.6", "119.29.29.29"};
    public static final String[] IPV6 = {
            "2001:4860:4860::8888", "2001:4860:4860::8844", "2606:4700:4700::1111", "2606:4700:4700::1001",
            "2620:fe::fe", "2620:fe::9", "2620:119:35::35", "2620:119:53::53",
            "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff", "2400:3200::1", "2400:3200:baba::1"};

    public static final FilterList HOSTS = new FilterList(DomainSet.of(Arrays.asList((
            "dns.google dns.google.com dns64.dns.google cloudflare-dns.com one.one.one.one dns.cloudflare.com "
            + "dns.quad9.net dns9.quad9.net dns10.quad9.net dns11.quad9.net doh.opendns.com doh.umbrella.com "
            + "doh.familyshield.opendns.com doh.sandbox.opendns.com dns.adguard.com dns.adguard-dns.com "
            + "unfiltered.adguard-dns.com family.adguard-dns.com dns.nextdns.io dns.alidns.com doh.pub dot.pub dns.pub "
            + "doh.360.cn dot.360.cn doh.cleanbrowsing.org doh.dns.sb dot.sb dns.mullvad.net doh.mullvad.net "
            + "freedns.controld.com dns.controld.com doh.xfinity.com dns.twnic.tw public.dns.iij.jp "
            + "doh.applied-privacy.net basic.rethinkdns.com max.rethinkdns.com sky.rethinkdns.com odvr.nic.cz "
            + "doh.libredns.gr dns.switch.ch jp.tiar.app wikimedia-dns.org doh.tiar.app dns0.eu zero.dns0.eu "
            + "mask.icloud.com mask-h2.icloud.com").split(" "))), DomainSet.EMPTY);

    private Bypass() {}
}
