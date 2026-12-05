#!/bin/sh
# Creates the local RSA key pair of the oms service tokens
set -eu
dir="$(dirname "$0")/keys"
mkdir -p "$dir"
if [ -e "$dir/b2b-oms.key.pem" ]; then
    echo "b2b-oms keys already exist"
    exit 0
fi
(umask 077 && openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out "$dir/b2b-oms.key.pem" 2>/dev/null)
openssl pkey -in "$dir/b2b-oms.key.pem" -pubout -out "$dir/b2b-oms.pub.pem"
echo "b2b-oms keys created in $dir"
