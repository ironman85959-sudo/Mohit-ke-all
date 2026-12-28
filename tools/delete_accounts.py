"""Account ka poora data hatata hai (messages chhodkar). Public log: sirf ginti, koi uid/URL nahi."""
import os, re, json, urllib.parse

CONTENT = ['posts', 'reels', 'stories', 'highlights', 'dreams']
BY_ID = ['wallets', 'dwallets', 'profileStyle', 'fcm', 'taskProgress']
CLOUD = 'axtvokee'
SUPA = 'https://kgdjbenofergrsxhnpro.supabase.co'

def urls(value):
    if isinstance(value, str):
        return set(re.findall(r'https://[^\s"\']+', value))
    if isinstance(value, dict):
        value = list(value.values())
    if isinstance(value, list):
        return set().union(*[urls(v) for v in value]) if value else set()
    return set()

def target(url):
    """Apni storage ki file pehchano; baaki links ko mat chhuo."""
    u = urllib.parse.urlsplit(url)
    parts = urllib.parse.unquote(u.path).split('/')[1:]
    if u.netloc == 'res.cloudinary.com' and len(parts) > 3 and parts[0] == CLOUD and parts[2] == 'upload':
        rest = parts[3:]
        versions = [i for i, p in enumerate(rest) if re.fullmatch(r'v\d+', p)]
        if versions:
            rest = rest[versions[0] + 1:]
        public_id = '/'.join(rest)
        if parts[1] != 'raw':
            public_id = public_id.rsplit('.', 1)[0]
        return ('cld', parts[1], public_id) if public_id else None
    if u.scheme + '://' + u.netloc == SUPA and parts[:4] == ['storage', 'v1', 'object', 'public'] and len(parts) > 5:
        return ('supa', parts[4], '/'.join(parts[5:]))
    return None

def owner(data):
    return data.get('userId') or data.get('uid') or data.get('authorId')

def main():
    import requests, firebase_admin
    from firebase_admin import credentials, firestore, auth
    live = os.environ.get('DELETE_LIVE') == 'true'
    firebase_admin.initialize_app(credentials.Certificate(json.loads(os.environ['SA'])))
    db = firestore.client()
    cld = (os.environ['CLD_KEY'], os.environ['CLD_SECRET'])
    supa = {'apikey': os.environ['SUPA_KEY'], 'Authorization': 'Bearer ' + os.environ['SUPA_KEY']}
    print('mode:', 'LIVE' if live else 'TEST (kuch delete nahi hoga)')
    a = requests.get(f'https://api.cloudinary.com/v1_1/{CLOUD}/ping', auth=cld, timeout=30).status_code
    b = requests.get(SUPA + '/storage/v1/bucket', headers=supa, timeout=30).status_code
    print(f'::notice::cloudinary={a} supabase={b}')
    if a != 200 or b != 200:
        print(f'::error::storage key check fail: cloudinary={a} supabase={b}')
        raise SystemExit(1)

    manual = os.environ.get('TARGET_UID', '').strip()
    uids = [manual] if manual else [d.id for d in db.collection('deletionRequests').limit(20).stream()]
    print('accounts:', len(uids))
    failed = 0
    for uid in uids:
        user = db.collection('users').document(uid).get()
        info = user.to_dict() or {}
        if info.get('suspended') or (info.get('strikes') or 0) >= 2:
            print('skip: suspended account')
            continue
        mine, media, keep = [], urls(info), set()
        for name in CONTENT + ['users', 'groups', 'messages', 'chats']:
            for d in db.collection_group(name).stream():
                data = d.to_dict() or {}
                if name in CONTENT and owner(data) == uid:
                    mine.append(d.reference)
                    media |= urls(data)
                elif not (name == 'users' and d.id == uid):
                    keep |= urls(data)  # dusron ke content / chat me lagi file bachani hai
        for d in db.collection_group('comments').stream():
            if owner(d.to_dict() or {}) == uid:
                mine.append(d.reference)
        files = {target(u) for u in media} - {target(u) for u in keep} - {None}
        print('docs:', len(mine), 'files:', len(files))
        if not live:
            continue
        ok = True
        for kind, bucket, path in files:
            if kind == 'cld':
                r = requests.delete(f'https://api.cloudinary.com/v1_1/{CLOUD}/resources/{bucket}/upload',
                                    params={'public_ids[]': path, 'invalidate': 'true'}, auth=cld, timeout=60)
            else:
                r = requests.delete(f'{SUPA}/storage/v1/object/{bucket}/{urllib.parse.quote(path)}', headers=supa, timeout=60)
            ok &= r.status_code in (200, 404)
        if not ok:
            failed += 1
            print('file delete fail hua; data rakha, agli baar phir koshish')
            continue
        for ref in mine:
            db.recursive_delete(ref)
        for name in BY_ID + ['users']:
            db.recursive_delete(db.collection(name).document(uid))
        try:
            auth.delete_user(uid)
        except auth.UserNotFoundError:
            pass
        db.collection('deletionRequests').document(uid).delete()
        print('done')
    if failed:
        raise SystemExit(1)

if __name__ == '__main__':
    main()
