<?php
/**
 * Plugin Name: OneBerlin App-Schnittstelle
 * Description: Liefert der OneStream-App das laufende Programm mit Titel, Künstler, Album und Cover sowie den Sendeplan. Liest die Metadaten der Mediathek-Dateien, die auch Radio und Streaming nutzen.
 * Version: 1.8.6
 * Author: MB Verlag & Media Sounds – OneBerlin
 */
if ( ! defined( 'ABSPATH' ) ) {
	exit;
}

function obapi_first_meta( $id, $pattern ) {
	$all = get_post_meta( $id );
	foreach ( $all as $k => $vals ) {
		if ( preg_match( $pattern, $k ) && isset( $vals[0] ) ) {
			$v = maybe_unserialize( $vals[0] );
			if ( is_scalar( $v ) && '' !== trim( (string) $v ) ) {
				return trim( (string) $v );
			}
		}
	}
	return '';
}

function obapi_term( $id, $needle ) {
	foreach ( get_object_taxonomies( 'attachment' ) as $tax ) {
		if ( false !== stripos( $tax, $needle ) ) {
			$t = wp_get_object_terms( $id, $tax, array( 'fields' => 'names' ) );
			if ( ! is_wp_error( $t ) && $t ) {
				return $t[0];
			}
		}
	}
	return '';
}

function obapi_cover_url( $v ) {
	if ( '' === $v ) {
		return '';
	}
	if ( ctype_digit( (string) $v ) ) {
		$u = wp_get_attachment_image_url( (int) $v, 'large' );
		return $u ? $u : '';
	}
	return preg_match( '#^https://#', $v ) ? $v : '';
}

/** Kuratierte Musikeinträge (obs_track) über die Mediathek-Datei finden. */
function obapi_curated( $att_id ) {
	$q = get_posts( array( 'post_type' => 'obs_track', 'post_status' => 'publish', 'posts_per_page' => 1, 'meta_key' => '_obs_file', 'meta_value' => (string) $att_id, 'fields' => 'ids' ) );
	return $q ? (int) $q[0] : 0;
}

function obapi_track_post( $pid ) {
	$att    = (int) get_post_meta( $pid, '_obs_file', true );
	$genres = wp_get_object_terms( $pid, 'obs_genre', array( 'fields' => 'names' ) );
	$thumb  = get_post_thumbnail_id( $pid );
	$cover  = $thumb ? (string) wp_get_attachment_image_url( $thumb, 'large' ) : '';
	$len    = 0;
	if ( $att ) {
		$m = wp_get_attachment_metadata( $att );
		$len = (int) ( $m['length'] ?? 0 );
	}
	return array(
		'id'      => $pid,
		'file_id' => $att,
		'title'   => html_entity_decode( get_the_title( $pid ), ENT_QUOTES, 'UTF-8' ),
		'artist'  => (string) get_post_meta( $pid, '_obs_artist', true ),
		'album'   => (string) get_post_meta( $pid, '_obs_album', true ),
		'no'      => (int) get_post_meta( $pid, '_obs_trackno', true ),
		'year'    => (string) get_post_meta( $pid, '_obs_year', true ),
		'genres'  => is_wp_error( $genres ) ? array() : $genres,
		'cover'   => $cover,
		'url'     => $att ? (string) wp_get_attachment_url( $att ) : '',
		'length'  => $len,
	);
}

/** Metadaten einer Audiodatei aus der Mediathek. */
function obapi_track( $id ) {
	$ck = 'obapi_t_' . (int) $id;
	$hit = get_transient( $ck );
	if ( is_array( $hit ) ) {
		return $hit;
	}
	$out = obapi_track_uncached( $id );
	set_transient( $ck, $out, HOUR_IN_SECONDS );
	return $out;
}

function obapi_track_uncached( $id ) {
	$pid = obapi_curated( $id );
	if ( $pid ) {
		$t = obapi_track_post( $pid );
		return array( 'id' => $id, 'title' => $t['title'], 'artist' => $t['artist'], 'album' => $t['album'], 'genre' => implode( ', ', $t['genres'] ), 'cover' => $t['cover'] );
	}
	$post = get_post( $id );
	if ( ! $post || 'attachment' !== $post->post_type ) {
		return array();
	}
	$id3 = wp_get_attachment_metadata( $id );
	$title = obapi_first_meta( $id, '/(^|_)(track_?)?(title|titel|song)(_|$)/i' );
	$artist = obapi_first_meta( $id, '/(artist|kuenstler|künstler|interpret)/i' );
	$album  = obapi_first_meta( $id, '/album/i' );
	$genre  = obapi_first_meta( $id, '/(genre)/i' );
	$cover  = obapi_first_meta( $id, '/(cover|artwork)/i' );
	if ( '' === $artist ) {
		$artist = obapi_term( $id, 'artist' ) ?: obapi_term( $id, 'kuenstler' );
	}
	if ( '' === $album ) {
		$album = obapi_term( $id, 'album' );
	}
	if ( '' === $genre ) {
		$genre = obapi_term( $id, 'genre' );
	}
	if ( '' === $title ) {
		$title = $post->post_title;
	}
	if ( '' === $artist && ! empty( $id3['artist'] ) ) {
		$artist = $id3['artist'];
	}
	if ( '' === $album && ! empty( $id3['album'] ) ) {
		$album = $id3['album'];
	}
	$url = obapi_cover_url( $cover );
	if ( '' === $url ) {
		$thumb = get_post_thumbnail_id( $id );
		if ( $thumb ) {
			$url = (string) wp_get_attachment_image_url( $thumb, 'large' );
		}
	}
	return array(
		'id'     => $id,
		'title'  => $title,
		'artist' => $artist,
		'album'  => $album,
		'genre'  => $genre,
		'cover'  => $url,
	);
}

function obapi_token_id( $src ) {
	if ( ! preg_match( '#/audio/([A-Za-z0-9_-]+)$#', (string) $src, $m ) ) {
		return 0;
	}
	$raw = base64_decode( strtr( $m[1], '-_', '+/' ) );
	return $raw && preg_match( '/^(\d+)\./', $raw, $n ) ? (int) $n[1] : 0;
}

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/now', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			$res  = rest_do_request( new WP_REST_Request( 'GET', '/oneradio/v1/now' ) );
			$data = $res->get_data();
			if ( ! is_array( $data ) ) {
				return new WP_REST_Response( array( 'show' => '', 'current' => null, 'next' => array() ), 200 );
			}
			$add = function ( $item ) {
				if ( ! is_array( $item ) ) {
					return $item;
				}
				$id = obapi_token_id( $item['src'] ?? '' );
				$item['meta'] = $id ? obapi_track( $id ) : new stdClass();
				return $item;
			};
			$data['current'] = isset( $data['current'] ) ? $add( $data['current'] ) : null;
			$data['next']    = array_map( $add, (array) ( $data['next'] ?? array() ) );
			$resp = new WP_REST_Response( $data, 200 );
			$resp->header( 'Cache-Control', 'no-store' );
			return $resp;
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/login', array(
		'methods'             => 'POST',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$u = wp_authenticate( sanitize_text_field( (string) $r->get_param( 'user' ) ), (string) $r->get_param( 'pass' ) );
			if ( is_wp_error( $u ) ) {
				return new WP_REST_Response( array( 'error' => 'Anmeldung fehlgeschlagen. Bitte Benutzername/E-Mail und Passwort prüfen.' ), 401 );
			}
			return array( 'token' => obapi_make_token( $u->ID ), 'name' => $u->display_name, 'plan' => obapi_plan( $u->ID ) );
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/me', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$uid = obapi_auth( $r );
			if ( ! $uid ) {
				return new WP_REST_Response( array( 'error' => 'Bitte anmelden.' ), 401 );
			}
			$u = get_userdata( $uid );
			$keys = array();
			foreach ( get_user_meta( $uid ) as $k => $v ) {
				if ( preg_match( '/(plan|premium|abo|tier|stufe|obs|onestream|subscr)/i', $k ) ) {
					$keys[ $k ] = mb_substr( (string) $v[0], 0, 120 );
				}
			}
			return array( 'name' => $u->display_name, 'plan' => obapi_plan( $uid ), 'plan_meta' => $keys );
		},
	) );
	register_rest_route( 'oneberlin-app/v1', '/catalog', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$logged = (bool) obapi_auth( $r );
			$data   = get_transient( 'obapi_catalog_v4' );
			if ( ! is_array( $data ) ) {
				$tracks = array();
				$albums = get_posts( array( 'post_type' => 'obs_album', 'post_status' => 'publish', 'posts_per_page' => 200, 'orderby' => 'date', 'order' => 'DESC' ) );
				foreach ( $albums as $al ) {
					$ids = get_post_meta( $al->ID, '_obs_album_tracks', true );
					$ids = is_array( $ids ) ? array_map( 'intval', $ids ) : array();
					if ( ! $ids ) {
						continue;
					}
					update_postmeta_cache( $ids );
					$thumb  = get_post_thumbnail_id( $al->ID );
					$cover  = $thumb ? (string) wp_get_attachment_image_url( $thumb, 'large' ) : '';
					$artist = (string) get_post_meta( $al->ID, '_obs_artist', true );
					$year   = (string) get_post_meta( $al->ID, '_obs_year', true );
					$name   = html_entity_decode( get_the_title( $al ), ENT_QUOTES, 'UTF-8' );
					$n      = 0;
					foreach ( $ids as $tid ) {
						if ( 'obs_track' !== get_post_type( $tid ) || 'publish' !== get_post_status( $tid ) ) {
							continue;
						}
						$t = obapi_track_post( $tid );
						if ( '' === $t['url'] ) {
							continue;
						}
						$n++;
						$t['album']       = $name;
						$t['no']          = $n;
						$t['album_cover'] = $cover;
						if ( '' === $t['artist'] ) {
							$t['artist'] = $artist;
						}
						if ( '' === $t['year'] ) {
							$t['year'] = $year;
						}
						if ( '' === $t['cover'] ) {
							$t['cover'] = $cover;
						}
						$tracks[] = $t;
					}
				}
				$data = array( 'tracks' => $tracks, 'genres' => array_values( array_unique( array_merge( array(), ...array_map( function ( $t ) {
					return $t['genres'];
				}, $tracks ) ) ) ) );
				set_transient( 'obapi_catalog_v4', $data, 10 * MINUTE_IN_SECONDS );
			}
			$data['locked'] = false;
			$resp = new WP_REST_Response( $data, 200 );
			$resp->header( 'Cache-Control', 'no-store' );
			return $resp;
		},
	) );
} );

add_action( 'save_post', function () {
	delete_transient( 'obapi_catalog_v4' );
} );


/* ---------- Weitere Radiosender, im WordPress-Menü "App-Radiosender" pflegbar ---------- */
add_action( 'init', function () {
	register_post_type( 'obapp_station', array(
		'labels'       => array( 'name' => 'App-Radiosender', 'singular_name' => 'Radiosender', 'add_new' => 'Sender hinzufügen', 'add_new_item' => 'Radiosender hinzufügen', 'edit_item' => 'Radiosender bearbeiten', 'menu_name' => 'App-Radiosender' ),
		'public'       => false,
		'show_ui'      => true,
		'show_in_rest' => false,
		'menu_icon'    => 'dashicons-microphone',
		'supports'     => array( 'title', 'thumbnail', 'page-attributes' ),
	) );
} );

add_action( 'add_meta_boxes', function () {
	add_meta_box( 'obapp_station', 'Sender-Daten', function ( $post ) {
		wp_nonce_field( 'obapp_station', 'obapp_station_n' );
		$u = (string) get_post_meta( $post->ID, '_obapp_stream', true );
		$d = (string) get_post_meta( $post->ID, '_obapp_desc', true );
		echo '<p><label><strong>Stream-Adresse (https)</strong><br><input type="url" name="obapp_stream" value="' . esc_attr( $u ) . '" style="width:100%" placeholder="https://…/stream.mp3"></label></p>';
		echo '<p><label><strong>Kurzbeschreibung (z. B. Genre, Stadt)</strong><br><input type="text" name="obapp_desc" value="' . esc_attr( $d ) . '" style="width:100%"></label></p>';
		echo '<p>Das Logo des Senders setzt du rechts als „Beitragsbild“. Die Reihenfolge steuerst du über „Reihenfolge“ (Attribute).</p>';
	}, 'obapp_station', 'normal', 'high' );
} );

add_action( 'save_post_obapp_station', function ( $id ) {
	if ( ! isset( $_POST['obapp_station_n'] ) || ! wp_verify_nonce( $_POST['obapp_station_n'], 'obapp_station' ) || ! current_user_can( 'edit_post', $id ) ) {
		return;
	}
	update_post_meta( $id, '_obapp_stream', esc_url_raw( trim( (string) ( $_POST['obapp_stream'] ?? '' ) ) ) );
	update_post_meta( $id, '_obapp_desc', sanitize_text_field( (string) ( $_POST['obapp_desc'] ?? '' ) ) );
} );

/* ---------- Standard-Sender Berlin (erscheinen automatisch, eigene unter "App-Radiosender" kommen dazu) ---------- */
function obapi_default_stations() {
	return array(
		array( 'name' => 'radioeins', 'stream' => 'https://dispatcher.rndfnk.com/rbb/radioeins/live/mp3/mid', 'desc' => 'rbb · Pop & Alternative' ),
		array( 'name' => 'rbb 88.8', 'stream' => 'https://dispatcher.rndfnk.com/rbb/rbb888/live/mp3/mid', 'desc' => 'rbb · Hits aus Berlin' ),
		array( 'name' => 'rbb24 Inforadio', 'stream' => 'https://dispatcher.rndfnk.com/rbb/inforadio/live/mp3/mid', 'desc' => 'rbb · Nachrichten & Information' ),
		array( 'name' => 'Fritz', 'stream' => 'https://dispatcher.rndfnk.com/rbb/fritz/live/mp3/mid', 'desc' => 'rbb · Junges Radio' ),
		array( 'name' => '98.8 KISS FM', 'stream' => 'https://stream.kissfm.de/kissfm/mp3-128/internetradio/', 'desc' => 'Berlin · Hits' ),
		array( 'name' => 'JAM FM', 'stream' => 'https://stream.jam.fm/jamfm-live/mp3-128/internetradio/', 'desc' => 'Berlin · Dance & Charts' ),
		array( 'name' => '104.6 RTL', 'stream' => 'https://stream.104.6rtl.com/rtl-live/mp3-192/internetradio/', 'desc' => 'Berlin · Hits' ),
		array( 'name' => 'FluxFM', 'stream' => 'https://streams.fluxfm.de/live/mp3-320/audio/', 'desc' => 'Berlin · Indie & Alternative' ),
		array( 'name' => 'Deutschlandfunk Kultur', 'stream' => 'https://st02.sslstream.dlf.de/dlf/02/128/mp3/stream.mp3', 'desc' => 'Berlin · Kultur & Musik' ),
		array( 'name' => 'Deutschlandfunk Nova', 'stream' => 'https://st03.sslstream.dlf.de/dlf/03/128/mp3/stream.mp3', 'desc' => 'Köln/Berlin · Wissen & Musik' ),
	);
}

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/stations',
 array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function () {
			$out = array();
			foreach ( get_posts( array( 'post_type' => 'obapp_station', 'post_status' => 'publish', 'posts_per_page' => 100, 'orderby' => 'menu_order title', 'order' => 'ASC' ) ) as $p ) {
				$u = (string) get_post_meta( $p->ID, '_obapp_stream', true );
				if ( 0 !== strpos( $u, 'https://' ) ) {
					continue;
				}
				$t = get_post_thumbnail_id( $p->ID );
				$out[] = array(
					'id'     => $p->ID,
					'name'   => html_entity_decode( get_the_title( $p ), ENT_QUOTES, 'UTF-8' ),
					'stream' => $u,
					'desc'   => (string) get_post_meta( $p->ID, '_obapp_desc', true ),
					'logo'   => $t ? (string) wp_get_attachment_image_url( $t, 'medium' ) : '',
				);
			}
			$have = array();
			foreach ( $out as $o ) {
				$have[] = $o['stream'];
			}
			foreach ( obapi_default_stations() as $i => $d ) {
				if ( ! in_array( $d['stream'], $have, true ) ) {
					$out[] = array( 'id' => 'std' . $i, 'name' => $d['name'], 'stream' => $d['stream'], 'desc' => $d['desc'], 'logo' => '' );
				}
			}
			$resp = new WP_REST_Response( $out, 200 );
			$resp->header( 'Cache-Control', 'public, max-age=60' );
			return $resp;
		},
	) );
} );

/* ---------- Streaming-Seite im Spotify-Aufbau (gleiches Layout wie die App) ---------- */
add_action( 'wp_head', function () {
	if ( ! is_page( 221332 ) ) {
		return;
	}
	echo '<style id="obapi-look">'
	. '.obs-app{--g:#D4AF37;--soft:#B9C6E3;background:#121212!important;border-radius:16px;padding:10px!important;color:#fff}'
	. '.obs-app .obs-top{display:flex!important;align-items:center;gap:16px;padding:6px 8px 12px!important}'
	. '.obs-app .obs-search{flex:1;max-width:520px;margin:0 auto}'
	. '.obs-app .obs-search input{background:#fff!important;color:#111!important;border-radius:999px!important;border:0!important;padding:11px 18px!important}'
	. '.obs-app .obs-premium-cta{background:#5B4BFF!important;color:#fff!important;border-radius:999px!important;font-weight:700;padding:9px 16px!important}'
	. '.obs-app .obs-tabs{display:flex!important;gap:8px;overflow-x:auto;padding:4px 8px 12px!important}'
	. '.obs-app .obs-tabs button{background:rgba(255,255,255,.09)!important;color:#fff!important;border:0!important;border-radius:999px!important;padding:8px 16px!important;font-size:14px!important;font-weight:600;white-space:nowrap}'
	. '.obs-app .obs-tabs button.is-on{background:#fff!important;color:#121212!important}'
	. '.obs-app .obs-view{background:#181818;border-radius:14px;padding:18px 18px 24px!important}'
	. '.obs-app .obs-sec-head h2,.obs-app .obs-sec-head h3{font-size:22px!important;font-weight:800!important;letter-spacing:-.2px}'
	. '.obs-app .obs-sec-head a{color:var(--soft)!important;font-size:13px;font-weight:700}'
	. '.obs-app .obs-card{background:rgba(255,255,255,.05)!important;border-radius:10px!important;padding:12px!important;transition:background .15s}'
	. '.obs-app .obs-card:hover{background:rgba(255,255,255,.13)!important}'
	. '.obs-app .obs-card img{border-radius:8px!important;box-shadow:0 8px 20px rgba(0,0,0,.35)}'
	. '.obs-app .obs-card strong{font-size:15px!important;font-weight:700}'
	. '.obs-app .obs-card-meta,.obs-app .obs-card small,.obs-app .obs-card span{color:var(--soft)}'
	. '.obs-app .obs-btn{background:var(--g)!important;color:#121212!important;border:0!important;border-radius:999px!important;font-weight:800}'
	. '@media(min-width:900px){'
	. '.obs-app{display:grid!important;grid-template-columns:240px minmax(0,1fr);grid-template-areas:"side top" "side main" "side live";gap:10px 12px;align-items:start}'
	. '.obs-app .obs-top{grid-area:top}'
	. '.obs-app .obs-tabs{grid-area:side;flex-direction:column!important;overflow:visible;position:sticky;top:90px;background:#181818;border-radius:14px;padding:12px!important;gap:2px}'
	. '.obs-app .obs-tabs button{background:transparent!important;color:var(--soft)!important;border-radius:8px!important;text-align:left;padding:11px 14px!important;font-size:15px!important}'
	. '.obs-app .obs-tabs button:hover{color:#fff!important}'
	. '.obs-app .obs-tabs button.is-on{background:rgba(255,255,255,.12)!important;color:#fff!important}'
	. '.obs-app .obs-genres{grid-area:side;display:none}'
	. '.obs-app .obs-view{grid-area:main}'
	. '.obs-app .obs-radio-live{grid-area:live}'
	. '.obs-app .obs-grid.obs-row{grid-template-columns:repeat(auto-fill,minmax(170px,1fr))!important}'
	. '}'
	. '</style>';
}, 99 );

add_action( 'rest_api_init', function () {
	register_rest_route( 'oneberlin-app/v1', '/audiobooks', array(
		'methods'             => 'GET',
		'permission_callback' => '__return_true',
		'callback'            => function ( WP_REST_Request $r ) {
			$uid    = obapi_auth( $r );
			$books  = array();
			$source = 'fallback';
			// Alle dürfen hören (mit Werbung): Katalog mit den Rechten des Inhabers abrufen
			$adm = get_users( array( 'role' => 'administrator', 'number' => 1, 'fields' => 'ID', 'orderby' => 'ID' ) );
			$cid = $adm ? (int) $adm[0] : (int) $uid;
			if ( $cid ) {
				wp_set_current_user( $cid );
				$res = rest_do_request( new WP_REST_Request( 'GET', '/onestream/v1/catalog' ) );
				$d   = $res->get_data();
				wp_set_current_user( 0 );
				if ( 200 === $res->get_status() && is_array( $d ) && isset( $d['items']['audiobook'] ) ) {
					$source = 'catalog';
					foreach ( (array) $d['items']['audiobook'] as $b ) {
						$ch = array();
						foreach ( (array) ( $b['chapters'] ?? array() ) as $c ) {
							$src = (string) ( $c['src'] ?? '' );
							if ( 0 === strpos( $src, '/' ) ) {
								$src = home_url( $src );
							}
							$ch[] = array( 'title' => (string) ( $c['title'] ?? '' ), 'src' => 0 === strpos( $src, 'https://' ) ? $src : '' );
						}
						$books[] = array(
							'id'       => (int) ( $b['id'] ?? 0 ),
							'title'    => (string) ( $b['title'] ?? '' ),
							'artist'   => (string) ( $b['artist'] ?? '' ),
							'cover'    => (string) ( $b['cover'] ?? '' ),
							'text'     => wp_strip_all_tags( (string) ( $b['text'] ?? '' ) ),
							'locked'   => false,
							'chapters' => $ch,
						);
					}
				}
			}
			if ( ! $books ) {
				foreach ( get_posts( array( 'post_type' => 'obs_audiobook', 'post_status' => 'publish', 'posts_per_page' => 50 ) ) as $p ) {
					$t = get_post_thumbnail_id( $p->ID );
					$books[] = array(
						'id'       => $p->ID,
						'title'    => html_entity_decode( get_the_title( $p ), ENT_QUOTES, 'UTF-8' ),
						'artist'   => 'OneBerlin Records',
						'cover'    => $t ? (string) wp_get_attachment_image_url( $t, 'large' ) : '',
						'text'     => wp_strip_all_tags( get_the_excerpt( $p ) ),
						'locked'   => true,
						'chapters' => array(),
					);
				}
			}
			$resp = new WP_REST_Response( array( 'source' => $source, 'books' => $books ), 200 );
			$resp->header( 'Cache-Control', 'no-store' );
			return $resp;
		},
	) );
} );

function obapi_secret() {
	return wp_salt( 'auth' ) . 'obapi';
}

function obapi_make_token( $uid ) {
	$exp = time() + 90 * DAY_IN_SECONDS;
	$sig = hash_hmac( 'sha256', $uid . '.' . $exp, obapi_secret() );
	return rtrim( strtr( base64_encode( $uid . '.' . $exp . '.' . $sig ), '+/', '-_' ), '=' );
}

function obapi_auth( WP_REST_Request $r ) {
	$h = $r->get_header( 'authorization' );
	if ( ! $h || ! preg_match( '/^Bearer\s+(\S+)$/i', $h, $m ) ) {
		return is_user_logged_in() ? get_current_user_id() : 0;
	}
	$raw = base64_decode( strtr( $m[1], '-_', '+/' ) );
	$p   = $raw ? explode( '.', $raw ) : array();
	if ( 3 !== count( $p ) || (int) $p[1] < time() ) {
		return 0;
	}
	return hash_equals( hash_hmac( 'sha256', $p[0] . '.' . $p[1], obapi_secret() ), $p[2] ) ? (int) $p[0] : 0;
}

/** Hörer-Stufe: premium oder free. Sucht in den Konto-Daten nach einer Premium-Kennzeichnung. */
function obapi_plan( $uid ) {
	foreach ( get_user_meta( $uid ) as $k => $v ) {
		if ( preg_match( '/(plan|premium|abo|tier|stufe)/i', $k ) && isset( $v[0] ) && preg_match( '/premium/i', (string) $v[0] ) ) {
			return 'premium';
		}
	}
	return 'free';
}

/* ===== Web-Player: eine Vollseite für Radio, Alben, Hörbücher (Shortcode [oneberlin_player]) ===== */
add_action( 'wp_head', function () {
	echo '<style id="obp-nobar">.oneradio-bar{display:none!important}body{padding-bottom:0!important}header.wp-block-template-part{position:static!important}.page-id-221332 .wp-block-post-title,.page-id-221332 .entry-title{display:none!important}.page-id-221332 .ogs-header{margin-bottom:12px!important}.page-id-221332 .obbs-banner{display:none!important}</style>';
}, 99 );

add_shortcode( 'oneberlin_player', function () {
	$uid   = get_current_user_id();
	$plan  = $uid ? obapi_plan( $uid ) : 'guest';
	$cfg   = array(
		'api'     => esc_url_raw( rest_url( 'oneberlin-app/v1/' ) ),
		'nonce'   => wp_create_nonce( 'wp_rest' ),
		'plan'    => $plan,
		'login'   => wp_login_url( home_url( '/stream/' ) ),
		'premium' => home_url( '/premium/' ),
		'home'    => home_url( '/' ),
		'logo'    => 'https://oneberlinmedia.de/wp-content/uploads/2026/12/OneBerlin-Radio-Bildmarke-sauber.png',
	);
	$vote = do_shortcode( '[oneberlin_hoererwahl target="radio"]' ) . do_shortcode( '[oneberlin_hoererwahl target="stream"]' );
	ob_start();
	?>
<style id="obp-css">
#obp{position:relative;width:100%;max-width:1400px;margin:24px auto;height:min(84vh,880px);min-height:560px;border-radius:14px;overflow:hidden;background:#fff;color:#1a1a1a;font-family:Inter,system-ui,sans-serif;display:grid;grid-template-columns:230px 1fr;grid-template-rows:1fr auto;grid-template-areas:"nav main" "bar bar"}
#obp *{box-sizing:border-box}
#obp a{color:inherit;text-decoration:none}
#obp button{font:inherit;color:inherit;border:0;background:none;cursor:pointer}
#obp .nav{grid-area:nav;background:#f6f6f6;padding:18px 12px;display:flex;flex-direction:column;gap:4px;overflow:auto}
#obp .brand{display:flex;align-items:center;gap:10px;font-weight:800;font-size:18px;padding:4px 10px 16px}
#obp .brand img{width:34px;height:34px;border-radius:8px;object-fit:contain;background:#14213A}
#obp .nav button,#obp .nav a.pl{display:flex;align-items:center;gap:12px;padding:11px 12px;border-radius:8px;color:#666;font-weight:700;font-size:15px;text-align:left;width:100%}
#obp .nav button:hover,#obp .nav a.pl:hover{color:#000}
#obp .nav button.on{color:#000;background:#efefef}
#obp .nav .sp{flex:1}
#obp .nav .back{font-size:13px;color:#666;padding:10px 12px}
#obp .main{grid-area:main;overflow:auto;background:linear-gradient(#f0f0f0,#fff 280px);margin:8px 8px 0 0;border-radius:10px;padding:0 24px 40px;scroll-behavior:smooth}
#obp .top{position:sticky;top:0;z-index:3;background:rgba(255,255,255,.94);backdrop-filter:blur(8px);padding:16px 0 12px;display:flex;gap:10px;flex-wrap:wrap;align-items:center}
#obp .chip{background:#e4e4e4;padding:8px 16px;border-radius:20px;font-size:14px;font-weight:600}
#obp .chip.on{background:#D4AF37;color:#121212}
#obp .who{margin-left:auto;font-size:13px;color:#666}
#obp .who a{color:#D4AF37;font-weight:700}
#obp h2{font-size:24px;font-weight:800;margin:26px 0 12px}
#obp .row{display:flex;gap:16px;overflow-x:auto;padding-bottom:6px;scrollbar-width:thin}
#obp .card{flex:none;width:170px;height:226px;border-radius:12px;position:relative;overflow:hidden;background:#efefef;cursor:pointer}
#obp .card img{position:absolute;inset:0;width:100%;height:100%;object-fit:cover}
#obp .card.logo img{object-fit:contain;padding:18px 18px 56px}
#obp .card:after{content:"";position:absolute;left:0;right:0;bottom:0;height:90px;background:linear-gradient(transparent,rgba(0,0,0,.8))}
#obp .card b{position:absolute;left:12px;right:12px;bottom:12px;z-index:2;font-size:15px;line-height:1.2}
#obp .feat{display:flex;align-items:center;gap:14px;border-radius:10px;background:#efefef;cursor:pointer;margin-top:8px;padding:10px 14px;max-width:420px}
#obp .feat:hover{background:#e4e4e4}
#obp .feat img{width:52px;height:52px;border-radius:8px;object-fit:contain;background:#14213A;flex:none}
#obp .feat .live{display:none}
#obp .feat .pbtn{margin-left:auto;width:40px;height:40px;font-size:16px}
#obp .ft{display:none}
#obp .play{width:54px;height:54px;border-radius:50%;background:#D4AF37;color:#121212;display:flex;align-items:center;justify-content:center;font-size:22px}
#obp .hd{display:flex;gap:22px;align-items:flex-end;padding-top:22px}
#obp .hd img{width:200px;height:200px;border-radius:8px;object-fit:cover;box-shadow:0 8px 30px rgba(0,0,0,.5)}
#obp .hd h1{font-size:clamp(28px,4vw,48px);margin:6px 0;line-height:1.05}
#obp .hd p{margin:0;color:#666}
#obp .trk{display:grid;grid-template-columns:34px 1fr auto;gap:12px;align-items:center;padding:10px 12px;border-radius:8px;cursor:pointer}
#obp .trk:hover{background:#e4e4e4}
#obp .trk.on b{color:#9a7a14}
#obp .trk em{font-style:normal;color:#666;text-align:center}
#obp .trk span{color:#666;font-size:13px}
#obp input.q{width:100%;max-width:520px;height:46px;border-radius:24px;border:0;background:#f0f0f0;color:#121212;padding:0 20px;border:1px solid #ddd;font-size:16px}
#obp .note{color:#666;font-size:14px;line-height:1.6}
#obp .btn{display:inline-flex;align-items:center;min-height:42px;padding:0 24px;border-radius:24px;background:#D4AF37;color:#121212!important;font-weight:800;margin:8px 8px 0 0}
#obp .btn.v{background:#5B4BFF;color:#fff!important}
#obp .bar{grid-area:bar;background:#f6f6f6;padding:10px 16px;display:grid;grid-template-columns:1fr 2fr 1fr;gap:16px;align-items:center;min-height:78px}
#obp .bm{display:flex;gap:12px;align-items:center;min-width:0}
#obp .bm img{width:56px;height:56px;border-radius:6px;object-fit:cover;background:#efefef;flex:none}
#obp .bm b{display:block;font-size:14px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#obp .bm span{display:block;font-size:12px;color:#666;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
#obp .bc{display:flex;flex-direction:column;align-items:center;gap:6px}
#obp .bc .ctl{display:flex;gap:18px;align-items:center}
#obp .bc .ctl button{font-size:18px;color:#666}
#obp .bc .ctl button:hover{color:#000}
#obp .bc .pp{width:40px;height:40px;border-radius:50%;background:#1a1a1a;color:#fff!important;font-size:16px}
#obp .pr{display:flex;gap:10px;align-items:center;width:100%;max-width:560px;font-size:11px;color:#666}
#obp .pr input{flex:1;accent-color:#D4AF37}
#obp .ad{font-size:11px;color:#666;text-align:right}
#obp .vote{background:#f6f6f6;color:#1a1a1a;border-radius:12px;padding:20px;margin-top:14px}
#obp .vote *{color:inherit}
#obp .stg{display:grid;grid-template-columns:repeat(auto-fill,minmax(210px,1fr));gap:12px}
#obp .stn{display:flex;align-items:center;gap:12px;padding:14px;border:1px solid #e3e3e3;border-radius:12px;background:#fff;cursor:pointer}
#obp .stn:hover{border-color:#D00000}
#obp .stn .pbtn{margin-left:auto;flex:none;width:38px;height:38px;border-radius:50%;background:#D00000;color:#fff;display:flex;align-items:center;justify-content:center;font-size:15px}
#obp .stn b{display:block;font-size:15px;line-height:1.25}
#obp .stn span.d{display:block;font-size:12px;color:#666;margin-top:2px}
#obp .stn.on{border-color:#D00000;background:#fff5f5}
#obp .tabs{display:none}
@media(max-width:820px){
#obp{grid-template-columns:1fr;grid-template-rows:1fr auto auto;grid-template-areas:"main" "bar" "nav"}
#obp .nav{flex-direction:row;padding:6px;justify-content:space-around;gap:0}
#obp .nav .brand,#obp .nav .sp,#obp .nav .back{display:none}
#obp .nav button,#obp .nav a.pl{flex-direction:column;gap:2px;font-size:11px;padding:6px 4px;justify-content:center;text-align:center;width:auto}
#obp .main{margin:0;border-radius:0;padding:0 14px 30px}
#obp .bar{grid-template-columns:1fr auto;padding:8px 12px;min-height:66px}
#obp .bar .ad,#obp .pr{display:none}
#obp .hd{flex-direction:column;align-items:flex-start}
#obp .card{width:140px;height:186px}
}
</style>
<div id="obp" data-cfg="<?php echo esc_attr( wp_json_encode( $cfg ) ); ?>">
	<div class="nav" id="obp-nav"></div>
	<div class="main" id="obp-main"></div>
	<div class="bar" id="obp-bar"></div>
	<div id="obp-vote" style="display:none"><div class="vote"><h2 style="margin-top:0">Du bestimmst mit</h2><p class="note" style="color:#555">Sag uns, welche Genres bei OneBerlin Radio und im Streaming im Mittelpunkt stehen sollen. Jede Woche zählt neu.</p><?php echo $vote; // phpcs:ignore ?></div></div>
</div>
<script id="obp-js">
(function(){
var root=document.getElementById('obp');if(!root)return;
var C=JSON.parse(root.getAttribute('data-cfg')),premium=C.plan==='premium';
var $=function(i){return document.getElementById(i)};
var main=$('obp-main'),nav=$('obp-nav'),bar=$('obp-bar'),voteBox=$('obp-vote');
var voteEl=voteBox.firstElementChild;var audio=new Audio();audio.preload='none';
var S={view:'home',chip:'Alle',albums:[],books:[],stations:[],radio:null,queue:[],qi:-1,mode:'',cur:null,detail:null,q:''};
function esc(t){return String(t==null?'':t).replace(/[&<>"]/g,function(c){return{'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]})}
function get(p){return fetch(C.api+p,{credentials:'same-origin',headers:{'X-WP-Nonce':C.nonce}}).then(function(r){if(!r.ok)throw 0;return r.json()})}
function load(){
 get('catalog').then(function(d){var m={};(d.tracks||[]).forEach(function(t){var k=t.album||'?';(m[k]=m[k]||{name:k,artist:t.artist,cover:t.album_cover||t.cover,tracks:[],genres:t.genres||[]}).tracks.push(t)});
  S.albums=Object.keys(m).map(function(k){m[k].tracks.sort(function(a,b){return a.no-b.no});return m[k]});render()}).catch(function(){});
 get('audiobooks').then(function(d){S.books=d.books||[];render()}).catch(function(){});
 get('stations').then(function(d){S.stations=Array.isArray(d)?d:[];render()}).catch(function(){});
 fetchNow(true);
}
function fetchNow(r){return get('now').then(function(d){S.radio=d;S.radioAt=Date.now();if(r)render();return d}).catch(function(){})}
function img(u,c){return u?'<img src="'+esc(u)+'" alt="" loading="lazy">':''}
function card(a,i,k,logo){return '<div class="card'+(logo?' logo':'')+'" data-k="'+k+'" data-i="'+i+'">'+img(a.cover||C.logo)+'<b>'+esc(a.name||a.title)+'</b></div>'}
function sec(t,h){return h?'<h2>'+esc(t)+'</h2>'+h:''}
function radioMeta(){return {}}
function radioFeat(){var m=radioMeta();return '<div class="feat" data-k="radio">'+img(C.logo)+'<div><b>OneBerlin Radio</b><br><span style="color:#b3b3b3;font-size:13px">● Live</span></div><span class="play pbtn">'+(S.mode==='radio'&&!audio.paused?'■':'▶')+'</span></div>'}
function ads(){return premium?'':'<p class="note" style="margin-top:22px">Werbung: Kostenlos hören mit Werbung dazwischen. <a href="'+C.premium+'" style="color:#D4AF37;font-weight:700">Mit Premium werbefrei</a>.</p>'}
function home(){
 var f=S.chip,on=function(x){return f==='Alle'||f===x},h='';
 h+='<div class="top">'+['Alle','Alben','Radio','Hörbücher','Podcasts'].map(function(c){return '<button class="chip'+(c===f?' on':'')+'" data-chip="'+c+'">'+c+'</button>'}).join('')+'<span class="who">'+(C.plan==='guest'?'<a href="'+C.login+'">Anmelden</a>':(premium?'Premium · werbefrei':'Angemeldet'))+'</span></div>';
 if(on('Radio'))h+=radioFeat()+(f==='Radio'?stationGrid():'');
 if(on('Alben'))h+=sec('Alben',S.albums.length?'<div class="row">'+S.albums.map(function(a,i){return card(a,i,'album')}).join('')+'</div>':(f==='Alben'?'<p class="note">Alben werden geladen …</p>':''));
 if(on('Hörbücher'))h+=sec('Hörbücher',S.books.length?'<div class="row">'+S.books.map(function(b,i){return card(b,i,'book')}).join('')+'</div>':(f==='Hörbücher'?'<p class="note">Hörbücher werden geladen …</p>':''));
 if(f==='Podcasts')h+='<h2>Podcasts</h2><p class="note">Hier erscheinen bald Podcasts.</p>';
 return h+ads();
}
function search(){
 var q=S.q.toLowerCase(),h='<div class="top"><input class="q" id="obp-q" placeholder="Was möchtest du hören?" value="'+esc(S.q)+'"></div>';
 if(!q)return h+'<p class="note">Suche nach Album, Künstler, Titel oder Hörbuch.</p>';
 var al=S.albums.filter(function(a){return (a.name+' '+a.artist).toLowerCase().indexOf(q)>-1});
 var tr=[];S.albums.forEach(function(a,ai){a.tracks.forEach(function(t,ti){if((t.title+' '+t.artist).toLowerCase().indexOf(q)>-1)tr.push([ai,ti,t])})});
 var bk=S.books.filter(function(b){return (b.title+' '+b.artist).toLowerCase().indexOf(q)>-1});
 if(al.length)h+=sec('Alben','<div class="row">'+al.map(function(a){return card(a,S.albums.indexOf(a),'album')}).join('')+'</div>');
 if(bk.length)h+=sec('Hörbücher','<div class="row">'+bk.map(function(b){return card(b,S.books.indexOf(b),'book')}).join('')+'</div>');
 if(tr.length)h+='<h2>Titel</h2>'+tr.map(function(x){return '<div class="trk" data-k="t" data-a="'+x[0]+'" data-t="'+x[1]+'"><em>♪</em><div><b>'+esc(x[2].title)+'</b><br><span>'+esc(x[2].artist)+'</span></div></div>'}).join('');
 if(!al.length&&!bk.length&&!tr.length)h+='<p class="note">Nichts gefunden.</p>';
 return h;
}
function stationGrid(){
 if(!S.stations.length)return '';
 return '<h2>Berliner Sender</h2><div class="stg">'+S.stations.map(function(a,i){var on=S.mode==='st'&&S.cur&&S.cur.url===a.stream&&!audio.paused;return '<div class="stn'+(on?' on':'')+'" data-k="st" data-i="'+i+'"><div><b>'+esc(a.name)+'</b><span class="d">'+esc(a.desc||'')+'</span></div><span class="pbtn">'+(on?'■':'▶')+'</span></div>'}).join('')+'</div>';
}
function radioView(){
 var h='<div class="top"><span class="chip on">Radio live</span></div>'+radioFeat()+stationGrid();
  return h+ads();
}
function detail(){
 var d=S.detail;if(!d)return home();
 var isB=d.kind==='book',x=d.item,list=isB?x.chapters.map(function(c,i){return{title:c.title,artist:x.artist,url:c.src,cover:x.cover,no:i+1}}):x.tracks;
 var h='<div class="top"><button class="chip" data-k="back">← Zurück</button></div><div class="hd">'+img(x.cover)+'<div><p>'+(isB?'Hörbuch':'Album')+'</p><h1>'+esc(x.name||x.title)+'</h1><p>'+esc(x.artist||'')+' · '+list.length+' '+(isB?'Kapitel':'Titel')+'</p></div></div>';
 var locked=isB&&list.every(function(c){return !c.url});
 if(locked)h+='<p class="note" style="margin-top:18px">Hörbücher gibt es mit Premium.</p>'+(C.plan==='guest'?'<a class="btn" href="'+C.login+'">Anmelden</a>':'')+'<a class="btn v" href="'+C.premium+'">Premium ansehen</a>';
 if(x.text)h+='<p class="note" style="margin-top:14px">'+esc(x.text)+'</p>';
 h+='<div style="margin-top:18px">'+list.map(function(t,i){return '<div class="trk'+(S.cur&&S.cur.url&&S.cur.url===t.url?' on':'')+'" data-k="play" data-i="'+i+'"><em>'+(i+1)+'</em><div><b>'+esc(t.title)+'</b></div><span></span></div>'}).join('')+'</div>';
 d.list=list;return h+ads();
}
function vote(){return '<div class="top"><span class="chip on">Du bestimmst mit</span></div><div id="obp-votehost"></div>'}
function render(){
 var h=S.view==='home'?(S.detail?detail():home()):S.view==='search'?search():S.view==='radio'?radioView():vote();
 if(voteEl.parentNode!==voteBox)voteBox.appendChild(voteEl);var sc=main.scrollTop;main.innerHTML=h;main.scrollTop=sc;
 if(S.view==='vote'){var host=$('obp-votehost');host.appendChild(voteEl)}
 navR();
}
function navR(){
 var it=[['home','⌂','Start'],['search','⌕','Suche'],['radio','◉','Radio live'],['vote','✚','Mitbestimmen']];
 nav.innerHTML='<a class="brand" href="'+C.home+'"><img src="'+C.logo+'" alt="">OneStream</a>'+it.map(function(i){return '<button data-v="'+i[0]+'" class="'+(S.view===i[0]?'on':'')+'">'+i[1]+'  '+i[2]+'</button>'}).join('')+'<a class="pl" href="'+C.premium+'" style="color:#9D93FF">★  Premium</a>';
}
function barR(){
 var c=S.cur||{},isR=S.mode==='radio'||S.mode==='st',m=radioMeta();
 var title=S.mode==='radio'?'OneBerlin Radio':(c.title||'Nichts ausgewählt'),sub=isR?'Live':(c.artist||''),cov=S.mode==='radio'?C.logo:(c.cover||C.logo);
 bar.innerHTML='<div class="bm">'+img(cov)+'<div style="min-width:0"><b>'+esc(title)+'</b><span>'+esc(sub)+'</span></div></div><div class="bc"><div class="ctl">'+(isR?'':'<button data-k="prev">⏮</button>')+'<button class="pp" data-k="pp">'+(audio.paused?'▶':'❚❚')+'</button>'+(isR?'':'<button data-k="next">⏭</button>')+'</div>'+(isR?'':'<div class="pr"><span id="obp-t">0:00</span><input id="obp-s" type="range" min="0" max="1000" value="0"><span id="obp-d">0:00</span></div>')+'</div><div class="ad">'+(premium?'werbefrei':'')+'</div>';
}
function fmt(s){s=Math.floor(s||0);return Math.floor(s/60)+':'+('0'+s%60).slice(-2)}
audio.addEventListener('timeupdate',function(){var s=$('obp-s');if(!s||!audio.duration)return;s.value=Math.round(audio.currentTime/audio.duration*1000);$('obp-t').textContent=fmt(audio.currentTime);$('obp-d').textContent=fmt(audio.duration)});
audio.addEventListener('play',function(){barR();render()});audio.addEventListener('pause',function(){barR();if(S.mode==='st')render()});
audio.addEventListener('ended',function(){if(S.mode==='radio'){startRadio()}else nextT()});
audio.addEventListener('error',function(){if(S.mode==='radio'){setTimeout(startRadio,3000)}});
function playQ(list,i){S.mode='q';S.queue=list.filter(function(t){return t.url});var t=list[i];S.qi=S.queue.indexOf(t);if(S.qi<0)return;S.cur=t;audio.src=t.url;audio.play().catch(function(){});barR()}
function nextT(){if(S.qi+1<S.queue.length){S.qi++;S.cur=S.queue[S.qi];audio.src=S.cur.url;audio.play();barR();render()}else{barR()}}
function prevT(){if(audio.currentTime>4||S.qi<1){audio.currentTime=0}else{S.qi--;S.cur=S.queue[S.qi];audio.src=S.cur.url;audio.play();barR();render()}}
function startRadio(){
 S.mode='radio';S.cur=null;
 fetchNow().then(function(d){var c=d&&d.current;if(!c||!c.src){barR();return}
  var t0=Date.now();audio.src=c.src;audio.addEventListener('loadedmetadata',function f(){audio.removeEventListener('loadedmetadata',f);try{audio.currentTime=(c.offset||0)+(Date.now()-t0)/1000}catch(e){}},{once:true});
  audio.play().catch(function(){});barR();render()})
}
document.addEventListener('click',function(e){
 if(!root.contains(e.target))return;
 var t=e.target.closest('[data-v],[data-chip],[data-k]');if(!t)return;
 if(t.dataset.v){S.view=t.dataset.v;S.detail=null;render();return}
 if(t.dataset.chip){S.chip=t.dataset.chip;render();return}
 var k=t.dataset.k;
 if(k==='radio'){if(S.mode==='radio'&&!audio.paused){audio.pause()}else startRadio();render();return}
 if(k==='st'){var st=S.stations[+t.dataset.i];if(S.mode==='st'&&S.cur&&S.cur.url===st.stream&&!audio.paused){audio.pause();render();return}S.mode='st';S.cur={title:st.name,artist:st.desc||'Live',cover:st.logo||'',url:st.stream};audio.src=st.stream;audio.play().catch(function(){});barR();render();return}
 if(k==='album'){S.detail={kind:'album',item:S.albums[+t.dataset.i]};S.view='home';render();return}
 if(k==='book'){S.detail={kind:'book',item:S.books[+t.dataset.i]};S.view='home';render();return}
 if(k==='back'){S.detail=null;render();return}
 if(k==='play'&&S.detail){playQ(S.detail.list,+t.dataset.i);render();return}
 if(k==='t'){var a=S.albums[+t.dataset.a];playQ(a.tracks,+t.dataset.t);return}
 if(k==='pp'){if(audio.src){audio.paused?audio.play():audio.pause()}else startRadio();return}
 if(k==='next'){nextT();return}if(k==='prev'){prevT();return}
});
main.addEventListener('input',function(e){if(e.target.id==='obp-q'){S.q=e.target.value;var p=e.target.selectionStart;render();var n=$('obp-q');n.focus();n.setSelectionRange(p,p)}});
bar.addEventListener('input',function(e){if(e.target.id==='obp-s'&&audio.duration)audio.currentTime=e.target.value/1000*audio.duration});
navR();barR();render();load();
})();
</script>
	<?php
	$out = ob_get_clean();
	// Stil und Skript am Seiteninhalt vorbei im Seitenfuß ausgeben, damit WordPress sie nicht verändert
	$extra = '';
	foreach ( array( '#<style id="obp-css">.*?</style>#s', '#<script id="obp-js">.*?</script>#s' ) as $re ) {
		if ( preg_match( $re, $out, $m ) ) {
			$extra .= $m[0];
			$out    = str_replace( $m[0], '', $out );
		}
	}
	add_action( 'wp_footer', function () use ( $extra ) {
		echo $extra; // phpcs:ignore
	}, 5 );
	return $out;
} );
