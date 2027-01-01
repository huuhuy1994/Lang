import sys
v=sys.argv[1]; p="tools/index.src.html"; s=open(p).read()
css={"khongcat":".dock .set{clip-path:none!important}","khongmo":".dock .glass,.scrim{backdrop-filter:none!important;-webkit-backdrop-filter:none!important}",
"khongvien":".dock .glass::after,.dock .drop::after{display:none!important}","khongbong":".dock .glass,.dock .drop{box-shadow:none!important}"}.get(v,"")
if css: s=s.replace("</style>",css+"</style>",1); open(p,"w").write(s)
print("bien the",v,bool(css))
