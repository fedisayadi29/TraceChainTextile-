# Problème métier : le passeport numérique du textile exporté

Le textile-habillement est un pilier des exportations tunisiennes, en grande partie en
sous-traitance pour des marques européennes. L'Union européenne généralise l'exigence de
transparence sur les produits : le règlement écoconception (ESPR, règlement (UE) 2024/1781)
prévoit un *passeport numérique de produit* (DPP), et le textile fait partie des premières
familles de produits visées. Pour l'exportateur, cela signifie prouver, lot par lot, l'origine
des matières, les étapes de fabrication et la conformité aux certifications exigées par la
marque cliente.

Aujourd'hui, ces preuves sont dispersées (fiches d'atelier, certificats PDF, courriels) et
simplement déclaratives : rien ne garantit qu'un enregistrement n'a pas été modifié après coup,
et la vérification d'un certificat auprès de l'organisme émetteur reste manuelle.

TraceChain Textile donne à chaque lot exporté une identité numérique :

- chaque opération (tissage, teinture, confection, contrôle qualité, expédition) est inscrite
  dans un **journal infalsifiable** : chaque maillon contient l'empreinte du précédent, toute
  modification a posteriori est détectée ;
- le certificat éventuellement associé à une opération est **vérifié automatiquement** auprès
  d'un organisme de certification (simulé), avec un fonctionnement dégradé si celui-ci est
  indisponible ;
- la marque, l'auditeur ou le consommateur consulte le **passeport public** du lot par un QR
  code, sans compte ;
- en cas de défaut, le lot est **rappelé**, et le rappel apparaît dans le passeport public.

Le périmètre est volontairement celui d'un prototype : les données sont fictives, l'organisme de
certification est simulé, et la plateforme anticipe le DPP textile sans prétendre être conforme
à des exigences réglementaires encore en cours de définition.
