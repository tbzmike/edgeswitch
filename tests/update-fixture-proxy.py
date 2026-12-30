"""Isolated emulator-only HTTPS CONNECT proxy, serves synthetic stable metadata and test signed APK."""
import socketserver,ssl,json,hashlib,sys,os
from pathlib import Path
payload=Path(sys.argv[1]).read_bytes();digest=hashlib.sha256(payload).hexdigest()
ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);ctx.load_cert_chain(sys.argv[2],sys.argv[3])
# Exact AOSP validation endpoints inside this throwaway emulator. No outbound relay.
validation={"www.google.com","connectivitycheck.gstatic.com","clients3.google.com","connectivitycheck.android.com","www.gstatic.com","play.googleapis.com"}
class Handler(socketserver.BaseRequestHandler):
 def handle(self):
  s=self.request;s.settimeout(25)
  try:
   def head(sock):
    b=b""
    while b"\r\n\r\n" not in b:
     v=sock.recv(1)
     if not v:raise EOFError()
     b+=v
     if len(b)>65536:raise ValueError()
    return b.decode("latin1").split("\r\n")[0].split()
   m,target,_=head(s)
   # Android may revalidate the already connected Wi-Fi through the test proxy.
   if m=="GET" and any(target=="http://"+host+"/generate_204" for host in validation):
    s.sendall(b"HTTP/1.1 204 No Content\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");return
   if m!="CONNECT" or target.split(":")[0] not in ({"api.github.com","github.com"}|validation):
    print("FIXTURE blocked",m,target,flush=True)
    s.sendall(b"HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");return
   s.sendall(b"HTTP/1.1 200 Connection established\r\n\r\n")
   with ctx.wrap_socket(s,server_side=True) as t:
    m,path,_=head(t)
    print("FIXTURE",m,target,path,flush=True)
    if m!="GET":return
    if target.split(":")[0] in validation and path=="/generate_204":
     t.sendall(b"HTTP/1.1 204 No Content\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");return
    if target.startswith("api.github.com") and path=="/repos/tbzmike/edgeswitch/releases/latest":
     good=Path("/tmp/edgefixture/good").exists()
     body=json.dumps({"draft":False,"prerelease":False,"tag_name":"v1.0.99","assets":[{"name":"EdgeSwitch-1.0.99.apk","state":"uploaded","browser_download_url":"https://github.com/tbzmike/edgeswitch/releases/download/v1.0.99/EdgeSwitch-1.0.99.apk","size":len(payload),"digest":"sha256:"+(digest if good else "0"*64)}],"body":"Local synthetic CI fixture (never published)"}).encode()
     typ="application/json"
    elif target.startswith("github.com") and path=="/tbzmike/edgeswitch/releases/download/v1.0.99/EdgeSwitch-1.0.99.apk":body=payload;typ="application/vnd.android.package-archive"
    else:
     t.sendall(b"HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n");return
    t.sendall(("HTTP/1.1 200 OK\r\nContent-Type: "+typ+"\r\nContent-Length: "+str(len(body))+"\r\nConnection: close\r\n\r\n").encode()+body)
   print("FIXTURE completed",path,len(body),flush=True)
  except (EOFError,OSError,ssl.SSLError,ValueError) as e:print("FIXTURE connection error",type(e).__name__,str(e),flush=True)
class Server(socketserver.ThreadingTCPServer):
 allow_reuse_address=True;daemon_threads=True
with Server(("0.0.0.0",8899),Handler) as server:
 print("FIXTURE listening",flush=True);server.serve_forever()
