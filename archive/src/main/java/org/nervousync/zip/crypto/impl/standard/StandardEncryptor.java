/*
 * Licensed to the Nervousync Studio (NSYC) under one or more
 * contributor license agreements. See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.nervousync.zip.crypto.impl.standard;

import org.nervousync.commons.Globals;
import org.nervousync.commons.zip.ZipGlobals;
import org.nervousync.exceptions.zip.ZipException;
import org.nervousync.zip.crypto.Cryptor;

/**
 * Encryptor implement of the standard
 *
 * @author Steven Wee	<a href="mailto:wmkm0113@gmail.com">wmkm0113@gmail.com</a>
 * @version $Revision: 1.0.0 $ $Date: Nov 29, 2017 17:08:31 $
 */
public final class StandardEncryptor implements Cryptor {

	/**
	 * <span class="en-US">Standard crypto engine</span>
	 * <span class="zh-CN">传统 ZIP 密码引擎</span>
	 */
	private final StandardCryptoEngine standardCryptoEngine;
	/**
	 * <span class="en-US">Encoded header bytes</span>
	 * <span class="zh-CN">编码后的头部字节</span>
	 */
	private byte[] headerBytes;

	/**
	 * Instantiates a new Standard encryptor.
	 *
	 * @param password the password
	 * @param crc      the crc
	 * @throws ZipException the zip exception
	 */
	public StandardEncryptor(final char[] password, final int crc) throws ZipException {
		if (password == null || password.length == 0) {
			throw new ZipException(0x0000001B0006L);
		}

		this.standardCryptoEngine = new StandardCryptoEngine();
		this.headerBytes = new byte[ZipGlobals.STD_DEC_HDR_SIZE];
		this.init(password, crc);
	}

	@Override
	public void process(final byte[] buff, final int start, final int len) throws ZipException {
		if (len < 0) {
			throw new ZipException(0x000000FF0001L);
		}

		try {
			for (int i = start; i < start + len; i++) {
				buff[i] = encryptByte(buff[i]);
			}
		} catch (Exception e) {
			throw new ZipException(0x0000001B000CL, e);
		}
	}

	/**
	 * Get header bytes byte [ ].
	 *
	 * @return the headerBytes
	 */
	public byte[] getHeaderBytes() {
		return headerBytes == null ? new byte[0] : headerBytes.clone();
	}

	/**
	 * <h3 class="en-US">Initialize the traditional ZIP encryption header</h3>
	 *
	 * <h3 class="zh-CN">初始化传统 ZIP 加密头</h3>
	 *
	 * @param password <span class="en-US">Password</span>
	 *                 <span class="zh-CN">用于条目加密或解密的密码</span>
	 * @param crc <span class="en-US">CRC</span>
	 *            <span class="zh-CN">CRC 校验状态</span>
	 * @throws ZipException <span class="en-US">If the ZIP data or archive operation is invalid</span>
	 *                      <span class="zh-CN">ZIP 数据无效或归档操作失败时抛出</span>
	 */
	private void init(final char[] password, final int crc) throws ZipException {
		if (password == null || password.length == 0) {
			throw new ZipException(0x0000001B0006L);
		}

		this.standardCryptoEngine.initKeys(password);
		this.headerBytes = this.generateRandomBytes();

		this.standardCryptoEngine.initKeys(password);

		this.headerBytes[ZipGlobals.STD_DEC_HDR_SIZE - 1] = (byte) (crc >>> 24);
		this.headerBytes[ZipGlobals.STD_DEC_HDR_SIZE - 2] = (byte) (crc >>> 16);

		this.process(this.headerBytes);
	}

	/**
	 * <h3 class="en-US">Generate random bytes for the encryption header</h3>
	 *
	 * <h3 class="zh-CN">为加密头生成随机字节</h3>
	 *
	 * @return <span class="en-US">Random encryption header bytes</span>
	 *         <span class="zh-CN">用于加密头的随机字节</span>
	 */
	private byte[] generateRandomBytes() {
		byte[] buffer = new byte[ZipGlobals.STD_DEC_HDR_SIZE];

		for (int i = 0; i < ZipGlobals.STD_DEC_HDR_SIZE; i++) {
			buffer[i] = this.encryptByte((byte) Globals.random(256));
		}

		return buffer;
	}

	/**
	 * <h3 class="en-US">Encrypt a byte and advance the ZipCrypto keys</h3>
	 *
	 * <h3 class="zh-CN">加密一个字节并更新 ZipCrypto 密钥</h3>
	 *
	 * @param b <span class="en-US">Plaintext byte</span>
	 *          <span class="zh-CN">明文字节</span>
	 * @return <span class="en-US">Encrypted byte</span>
	 *         <span class="zh-CN">密文字节</span>
	 */
	private byte encryptByte(final byte b) {
		byte temp = (byte) (b ^ this.standardCryptoEngine.processByte() & 0xFF);
		this.standardCryptoEngine.updateKeys(b);
		return temp;
	}
}
