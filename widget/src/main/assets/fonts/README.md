# 跑马灯字体资源

`MarqueeFont` 枚举按下面的文件名在 `assets/fonts/` 下查找字体（ttf / otf / ttc）。
文件存在时加载该字体；不存在或解析失败时自动回退到系统字族（黑体类 -> sans-serif，宋体类 -> serif），不会崩溃。

| 字体选项 | 文件名 | 回退系统字族 | 当前是否内置 |
|---|---|---|---|
| 黑体 | `heiti.ttf` | sans-serif | 否（使用系统黑体） |
| 仿宋 | `fangsong.ttf` | serif | 否（使用系统宋体） |
| 小篆 | `xiaozhuan.otf` | serif | 是（崇羲篆體，免费商用，含简繁字形映射） |
| 毛草 | `maocao.ttf` | serif | 是（云峰飞云体，免费商用） |
| 正楷 | `zhengkai.ttf` | serif | 是（阿里妈妈东方大楷，免费商用） |
| 行书 | `xingshu.ttf` | serif | 是（鸿雷行书简体，免费商用） |
| 行楷 | `xingkai.ttf` | serif | 是（啬庐支离行楷，免费商用） |
| 徐静蕾 | `xujinglei.ttf` | serif | 是（方正静蕾体） |
| 圆润体 | `round.ttf` | sans-serif | 是（站酷快乐体，OFL 1.1，圆润手写风） |

## 补充字体文件

黑体、仿宋等未内置字体，把已获授权的字体文件按上表文件名放入本目录
（`widget/src/main/assets/fonts/`）后重新构建即可生效，无需改动代码。
也可以放到宿主 app 的 `app/src/main/assets/fonts/`，同名文件会覆盖库内资源。

## 字体许可

内置字体均为作者/厂商声明免费商用的字体：

- `maocao.ttf` — 云峰飞云体，云峰字库出品，免费商用；禁止二次修改字体、禁止销售字体。
- `zhengkai.ttf` — 阿里妈妈东方大楷，阿里妈妈出品，全平台永久免费商用；不得修改字体文件、不得单独出售/转授权。
- `xingshu.ttf` — 鸿雷行书简体，林鸿雷出品，全渠道免费商用；不可修改或制作衍生字体，不可用于商标、转售品或嵌入式用途。
- `xiaozhuan.otf` — 崇羲篆體（Chong Xi Small Seal）Version 1.0（2022/06/16），王心怡、季旭昇制作，中央研究院「小學堂」文字學資料庫出品，
  以《說文解字》大徐本为依据，收录 11,598 字（繁体覆盖 8,591 字、简体覆盖 3,874 字）。
  采用 CC-BY-ND-3.0-TW-or-later 授权：个人与企业均可免费商用（含商业性利用），须表彰原作者姓名，且不得修改字体文件
  （详见同目录 `LICENSE-ChongXi.txt`，来源：https://xiaoxue.iis.sinica.edu.tw/chongxi/）。
  由于小篆只有传统字形，项目内置 OpenCC 简繁映射表 `xiaozhuan_s2t.txt`（按该字体 cmap 预筛选，仅保留繁体篆形存在的简体字），
  渲染「欢迎使用跑马灯」等简体文案时自动映射为繁体篆形（如 欢→歡、马→馬、灯→燈、鸭→鴨），
  GB/T 2312 常用字覆盖率由直接映射的 57.3% 提升至约 85.1%，其余仍缺字的现代汉字由渲染层回退系统字体。
- `xingkai.ttf` — 啬庐支离行楷（SeLuZhiliKai-Regular，Version 8.1，收录 9534 汉字），作者 CALL ME 大王（gradetwo），
  汉字字形基于 Arphic Public License 1999（文鼎公众授权书，APL），个人与企业均可免费商用；
  再分发须保留原版权与授权文件（见同目录 `LICENSE-SeLuZhiliKai-APL.txt`、`NOTICE-SeLuZhiliKai.txt`），禁止单独出售字体文件。
  项目地址：https://github.com/gradetwo/fushan
- `xujinglei.ttf` — 方正静蕾体（FZJLJW--GB1-0），版权归北京北大方正电子有限公司所有，
  个人非商业使用免费；商业用途需向方正字库取得授权。
- `round.ttf` — 站酷快乐体（ZCOOL KuaiLe Regular），Copyright 2018 The ZCOOL KuaiLe Project Authors，
  采用 SIL Open Font License 1.1 授权，可免费商用（详见同目录 `OFL-ZCOOLKuaiLe.txt`，来源：https://github.com/googlefonts/zcool-kuaile）。
