c=open('rt/live.rules').read()
i=c.index('function prices()'); j=c.index('}',c.index('return {',i))
have=c[i:j]
add=[p for p in "'midnight':60,'mango':60,'mint':60,'berry':70,'flame':70,'steel':70,'peacock':80,'blush':80,'galaxy':90,'sand':90,'aurora':100,'cherry':100,'ocean2':120,'grape':120,'lime':150,'cyber':180,'snow':200".split(',') if p.split(':')[0] not in have]
open('rt/live.rules','w').write(c[:j]+''.join(','+p for p in add)+c[j:])
