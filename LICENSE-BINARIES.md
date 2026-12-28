# CAV Runtime binaries: licence terms

Version 1.0, 28 December 2026. Copyright 2026 Bit Lake Lab LLC.

In short: you may use CAV Runtime free of charge, commercially too, and ship it unmodified inside
the applications you build. You may not modify it, sell it on its own or reverse engineer it. The
summary is for convenience; the terms are the sections below.

The source code in this repository is licensed under the Apache License 2.0 ([LICENSE](LICENSE)).
That licence does **not** cover the prebuilt CAV Runtime binaries, which these terms do:

| file | where it ships |
|---|---|
| `libmesh_ffi.so` (`arm64-v8a`, `x86_64`) | the `cav-runtime-android` AAR, the `android` natives bundle |
| `libmesh_ffi.dylib`, `libmesh_ffi.so`, `mesh_ffi.dll` (desktop) | the `cav-runtime-jvm` jar, the `jvm` natives bundle |
| `libmesh_ffi.a` (`ios-arm64`, `ios-simulator-arm64`) | the `cav-runtime-ios*` klibs, the `ios` natives bundle |

The natives bundles are attached to this repository's GitHub Releases.

The binaries are proprietary software of Bit Lake Lab LLC ("Bit Lake Lab", "we"). They are
distributed in binary form only; their source code is not published. By using or distributing them
you accept the terms below. If you do not accept them, do not use the binaries.

## 1. What you may do

Free of charge, for any lawful purpose, commercial use included, we grant you a worldwide,
non-exclusive licence to:

- **use** the binaries, and make the copies you need to develop, test, build and run your software
  (your own machines, build servers, containers and internal package mirrors included);
- **distribute them inside your applications**, to your users and through app stores, package
  repositories or any other channel. Your users may run them as part of your application.

Your application stays yours. It can be sold, and it does not have to be open source.

Linking the binaries into your application, and signing, compressing or stripping the result as
part of a normal build, do not count as modifying them.

## 2. The conditions

- Distribute the binaries unmodified, and as part of an application that does something of its own.
- Include the notices of the third-party software inside the binaries: the file
  `THIRD-PARTY-NOTICES.txt`, or its text, wherever your application shows its licences or credits.
- Do not remove or change the copyright and licence notices that come with the binaries.

## 3. What you may not do

- Sell, rent or publish the binaries on their own, or present them as your own work.
- Modify them, or decompile, disassemble or otherwise reverse engineer them, except where the law,
  or the licence of a third-party component, allows it despite this restriction.

If you need something these terms do not allow, write to contact@bitlakelab.com.

## 4. What these terms do not cover

- **This repository's source code**, which is under the Apache License 2.0. That includes the C
  header `cavs_mesh.h`: your own code can call the binaries through it.
- **Third-party software** inside the binaries. Each component is under its own licence, listed in
  [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt), and nothing here limits the rights it gives
  you.
- **AI models.** Each model has the licence its publisher gives it, whether you get it through the
  catalog or bring your own. Read it before you use the model in a product.

## 5. Ownership

The binaries are licensed, not sold. Bit Lake Lab and its licensors keep every right not granted
here. These terms give no right to our names, logos or trademarks, but you may say truthfully that
your application uses CAV Runtime.

## 6. Versions and duration

These terms apply to every version that names them, and to the earlier versions whose copy of this
file was marked as a draft. A later version may come with different terms; they do not change the
terms of the versions already published.

The licence ends if you break these terms and do not put it right within 30 days of learning of it.
You must then stop using and distributing the binaries. Users who already have your application may
go on using it.

## 7. No warranty

The binaries are provided "as is" and "as available". To the extent the law allows, we make no
warranties of any kind, express or implied, including merchantability, fitness for a particular
purpose, non-infringement, or that the binaries or what the models produce will be accurate,
uninterrupted or free of errors.

## 8. Limitation of liability

To the extent the law allows, Bit Lake Lab is not liable for indirect, incidental, special or
consequential damages, or for the loss of data, profits or business, arising from the binaries or
from these terms. Our total liability for any claim is limited to the amount you paid us for the
binaries in the twelve months before the claim, or US$10 if you paid nothing. Nothing here limits
liability, or rights you have as a consumer, that cannot be limited by contract.

## 9. Governing law

These terms are governed by the laws of the State of Texas, United States, without regard to
conflict-of-law rules. If you are a consumer, you also keep the protection of the mandatory laws of
the country where you live, and you may bring a claim in its courts.

Contact: contact@bitlakelab.com
