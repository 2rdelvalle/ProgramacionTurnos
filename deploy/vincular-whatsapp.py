"""Ejecutar en la VM. No imprime claves. Genera el QR local para vincular el telefono."""
import base64
import json
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError

config = dict(line.split('=', 1) for line in Path('.env').read_text().splitlines() if '=' in line)
def api(path, body=None):
    req = Request('http://127.0.0.1:8085'+path,
        data=None if body is None else json.dumps(body).encode(),
        headers={'apikey':config['EVOLUTION_KEY'], 'Content-Type':'application/json'})
    with urlopen(req, timeout=30) as response: return json.load(response)

nombre = 'mardique-produccion'
try:
    estado = api('/instance/connectionState/'+nombre)
except HTTPError as error:
    if error.code != 404: raise
    api('/instance/create', {'instanceName':nombre, 'integration':'WHATSAPP-BAILEYS', 'qrcode':False})
    estado = api('/instance/connectionState/'+nombre)
if estado.get('instance', {}).get('state') == 'open':
    print('WhatsApp ya esta vinculado.')
else:
    qr = api('/instance/connect/'+nombre)
    imagen = qr.get('base64')
    if imagen:
        Path('whatsapp-qr.png').write_bytes(base64.b64decode(imagen.split(',')[-1]))
        Path('whatsapp-qr.png').chmod(0o600)
        print('QR generado en whatsapp-qr.png. Caduca; regenerar si es necesario.')
    else:
        print('La instancia esta preparandose. Vuelva a ejecutar para obtener el QR.')
