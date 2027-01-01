#!/usr/bin/env python3
"""Transfer a public APK v2/v3 signature block, without transferring any key."""
import argparse, base64, hashlib, json, struct
from pathlib import Path

MAGIC = b"APK Sig Block 42"

def digest(data):
    return hashlib.sha256(data).hexdigest()

def directory(data):
    end = len(data)-22
    if end < 0 or data[end:end+4] != b"PK\x05\x06" or data[end+20:] != b"\0\0":
        raise ValueError("Expected ordinary ZIP with no comment")
    size, offset = struct.unpack_from("<II",data,end+12)
    if offset+size != end or data[end-20:end-16] == b"PK\x06\x07":
        raise ValueError("Unexpected central directory or ZIP64")
    return offset

def insert(unsigned,block):
    offset=directory(unsigned)
    if len(block)<32 or block[-16:]!=MAGIC:
        raise ValueError("Invalid APK signing block trailer")
    b=struct.unpack_from("<Q",block,len(block)-24)[0]
    start=len(block)-b-8
    if start<0 or start>=4096 or start not in (0,(-offset)%4096) or any(block[:start]):
        raise ValueError("Unexpected signing-block alignment padding")
    a=struct.unpack_from("<Q",block,start)[0]
    if a!=b or a!=len(block)-start-8:
        raise ValueError("APK signing block size mismatch")
    signed=bytearray(unsigned[:offset]+block+unsigned[offset:])
    struct.pack_into("<I",signed,len(signed)-6,offset+len(block))
    return bytes(signed)

def extract(unsigned,signed):
    offset=directory(unsigned)
    signed_offset=directory(signed)
    if signed_offset<=offset:
        raise ValueError("No inserted signature block")
    block=signed[offset:signed_offset]
    if insert(unsigned,block)!=signed:
        raise ValueError("APK content changed besides v2/v3 signing")
    return {"unsigned_sha256":digest(unsigned),"signed_sha256":digest(signed),
            "block":base64.b64encode(block).decode("ascii")}

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("mode",choices=["extract","apply"])
    ap.add_argument("unsigned",type=Path)
    ap.add_argument("signed",type=Path)
    ap.add_argument("patch",type=Path)
    args=ap.parse_args()
    unsigned=args.unsigned.read_bytes()
    if args.mode=="extract":
        patch=extract(unsigned,args.signed.read_bytes())
        args.patch.write_text(json.dumps(patch,sort_keys=True)+"\n")
    else:
        patch=json.loads(args.patch.read_text())
        if digest(unsigned)!=patch["unsigned_sha256"]:
            raise ValueError("Unsigned input hash mismatch")
        signed=insert(unsigned,base64.b64decode(patch["block"],validate=True))
        if digest(signed)!=patch["signed_sha256"]:
            raise ValueError("Signed result hash mismatch")
        args.signed.write_bytes(signed)
    print("Exact unsigned/signed APK SHA256:",patch["unsigned_sha256"],patch["signed_sha256"])

if __name__=="__main__":
    main()
