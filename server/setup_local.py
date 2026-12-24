"""Create a loopback TLS identity and a revocable local pairing code. Never print secrets."""
import argparse
import datetime as dt
import ipaddress
import os
from pathlib import Path
import secrets
import subprocess

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.x509.oid import NameOID

HOME = Path(__file__).resolve().parents[1] / ".tools" / "p2"


def setup(home: Path, rotate=False):
    home.mkdir(parents=True, exist_ok=True, mode=0o700)
    key, cert, code = (home / x for x in ["tls.key", "tls.crt", "pairing"])
    if not key.exists() and not cert.exists():
        private = ec.generate_private_key(ec.SECP256R1())
        subject = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "Curiosity USB trial")])
        now = dt.datetime.now(dt.timezone.utc)
        leaf = (x509.CertificateBuilder().subject_name(subject).issuer_name(subject)
                .serial_number(x509.random_serial_number()).public_key(private.public_key())
                .not_valid_before(now-dt.timedelta(days=1)).not_valid_after(now+dt.timedelta(days=365))
                .add_extension(x509.SubjectAlternativeName([x509.IPAddress(ipaddress.ip_address("127.0.0.1"))]), False)
                .add_extension(x509.BasicConstraints(ca=False, path_length=None), True)
                .sign(private, hashes.SHA256()))
        with key.open("xb") as f:
            os.chmod(key, 0o600)
            f.write(private.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8,
                                          serialization.NoEncryption()))
        cert.write_bytes(leaf.public_bytes(serialization.Encoding.PEM))
    if not cert.exists() or not key.exists():
        raise RuntimeError("Incomplete local certificate pair")
    if rotate or not code.exists():
        new = home / "pairing.new"
        new.write_text(secrets.token_hex(8), encoding="ascii")
        os.chmod(new, 0o600)
        new.replace(code)


def pilot_key(home: Path):
    # Use a different application ID and keystore for the update exercise. Never replace an existing pair.
    password, store = home / "password", home / "pilot.p12"
    if store.exists():
        if not password.is_file():
            raise RuntimeError("Restore the original pilot password")
        return
    if password.exists():
        raise RuntimeError("Restore the original pilot keystore")
    with password.open("x", encoding="ascii") as f:
        os.chmod(password, 0o600)
        f.write(secrets.token_hex(24))
    subprocess.run(["keytool", "-genkeypair", "-keystore", str(store), "-storetype", "PKCS12",
                    "-storepass:file", str(password), "-alias", "pilot", "-keyalg", "RSA",
                    "-keysize", "3072", "-validity", "10000", "-dname", "CN=Curiosity Pilot"], check=True)
    os.chmod(store, 0o600)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--rotate", action="store_true")
    setup(HOME, parser.parse_args().rotate)
    pilot_key(HOME)
    print("Local TLS and pairing file ready in .tools/p2")
